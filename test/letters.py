#!/usr/bin/env python3
"""Tests the office details and the letters to people to notify. Everything it creates is removed, and the office details are put back.
Usage: letters.py <base url> <command that runs psql on the trial database> <address of the mail server's page> <its container> <file with its password> <web container>"""
import os, struct, zlib
from trial import *

MARK = 'zl test ' + secrets.token_hex(4)
CODE = 'zl' + secrets.token_hex(4)
WEB = sys.argv[6]
WORK = ['ApplnView', 'ApplnEdit', 'StartService', 'CompleteService', 'RevertService', 'slNotify', 'PartySave', 'PartySearch', 'SourceSave', 'SourceSearch']
make_users({'zl_all': ('true', None), 'zl_work': ('true', WORK), 'zl_nodoc': ('true', [r for r in WORK if r != 'SourceSave']), 'zl_view': ('true', ['ApplnView'])})
STARTED = sql('SELECT now()::timestamp')
OLD_OFFICE = sql('SELECT row_to_json(o) FROM system.office o').replace("'", "''")


def png(width, height, colour=b'\x10\x80\x40'):
    part = lambda kind, data: struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))
    return b'\x89PNG\r\n\x1a\n' + part(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 2, 0, 0, 0)) + part(b'IDAT', zlib.compress((b'\0' + colour * width) * height)) + part(b'IEND', b'')


def pages(pdf):
    """The text of each page."""
    copy = f'/tmp/{CODE}/PdfText.java'
    source = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'PdfText.java')).read()
    run = lambda command, data: subprocess.run(['docker', 'exec', '-i', WEB, 'sh', '-c', command], input=data, capture_output=True)
    run(f'mkdir -p /tmp/{CODE} && cat > {copy}', source.encode())
    got = run(f'java -Xmx128m -cp "$(find /opt/payara -name "openpdf*.jar" | head -1)" {copy}', pdf)
    run(f'rm -r /tmp/{CODE}', b'')
    return [re.sub(r'\s+', ' ', page) for page in got.stdout.decode().split('\f')[:-1]] or [got.stderr.decode()[-500:]]


office = lambda what: sql(f'SELECT {what} FROM system.office')
GOOD = dict(name='Trial Tūī Office', address='PO Box 1\r\nHoniara', phone='12345', email='lands@example.org')


def save_office(user=None, files=None, **fields):
    user = user or all_
    user.get('/office.xhtml')
    return user.submit('/office.xhtml', 'office', 'save', files=files or {'logo': ('', b'')}, **(GOOD | fields))


def boxes(user, *numbers):
    found = {}
    for r in re.findall(r'<tr[^>]*>.*?</tr>', user.raw, re.S):
        for n in numbers:
            if f'L{n}<' in r:
                found[re.search(r'name="notify:(people:\d+:tick)"', r).group(1)] = 'on'
    return found


def write(button, *numbers, user=None, **fields):
    user = user or work
    user.get(list_)
    return user.submit(list_, 'notify', button, **({'heading': 'About #{property}', 'text': 'Dear #{name}'} | fields | boxes(user, *numbers)))


documents = lambda: int(sql(f"SELECT count(*) FROM application.application_uses_source WHERE application_id = '{job}'"))

try:
    all_, work = Browser().login('zl_all'), Browser().login('zl_work')
    all_.get('/job-edit.xhtml').submit('/job-edit.xhtml', 'job', 'addTask', task_input='slNotify')
    all_.submit('/job-edit.xhtml', 'job', 'save', description=MARK, name='Zed', lastName='Letters', address='1 Test Street', gender_input='female')
    job = all_.url.split('id=')[-1]
    number = sql(f"SELECT nr FROM application.application WHERE id = '{job}'")
    notify = sql(f"SELECT id FROM application.service WHERE application_id = '{job}'")
    path, list_ = f'/job.xhtml?id={job}', f'/notify-list.xhtml?task={notify}'
    lands = [r.split('|') for r in sql("""SELECT id, trim(concat_ws(' ', name_firstpart, name_lastpart)) FROM administrative.ba_unit WHERE status_code = 'current' AND classification_code IS NULL AND redact_code IS NULL
        ORDER BY name_firstpart, name_lastpart LIMIT 3""").split('\n')]
    if sql(f"SELECT assignee_id FROM application.application WHERE id = '{job}'") == '':
        all_.get(path).submit(path, 'tasks', 'assign')
    # L1 and L2 are ordinary (L2 is marked as unrestricted), L3 has no address, L4 and L5 are protected, L6 has no property of their own
    sql(f"""UPDATE application.service SET status_code = 'pending' WHERE id = '{notify}';
        INSERT INTO application.application_property (id, application_id, name_firstpart, name_lastpart, ba_unit_id, change_user) SELECT uuid_generate_v1()::text, '{job}', name_firstpart, name_lastpart, id, 'zl' FROM administrative.ba_unit WHERE id IN ('{lands[0][0]}', '{lands[1][0]}', '{lands[2][0]}');
        INSERT INTO address.address (id, description, change_user) SELECT '{CODE}a' || i, i || E' Test Street\\nAuki', 'zl' FROM generate_series(1, 6) i;
        INSERT INTO party.party (id, type_code, name, last_name, address_id, classification_code, redact_code, change_user) SELECT '{CODE}p' || i, 'naturalPerson', '{MARK}', CASE i WHEN 1 THEN 'Māori ’Are’are <b>x</b> L1' ELSE 'L' || i END,
            CASE WHEN i <> 3 THEN '{CODE}a' || i END, CASE i WHEN 2 THEN '01SEC_Unrestricted' WHEN 4 THEN '02SEC_Restricted' END, CASE i WHEN 5 THEN '02SEC_Restricted' END, 'zl' FROM generate_series(1, 6) i;
        INSERT INTO application.notify (id, service_id, party_id, change_user) SELECT id, '{notify}', id, 'zl' FROM party.party WHERE name = '{MARK}';
        INSERT INTO application.notify_property (notify_id, ba_unit_id, change_user) SELECT '{CODE}p' || i, '{lands[0][0]}', 'zl' FROM generate_series(1, 5) i; INSERT INTO application.notify_property (notify_id, ba_unit_id, change_user) VALUES ('{CODE}p1', '{lands[1][0]}', 'zl')""")
    sql('DELETE FROM system.office')

    # The office
    check('only those who manage the settings may see the office details', work.get('/office.xhtml').status == 403)
    check('the settings lead there', 'office.xhtml' in all_.get('/settings.xhtml').raw)
    check('letters need the office first', 'Letters need the name and address' in write('checkLetters', 1).text, work.text[-300:])
    for wrong in ({'name': ' '}, {'email': 'nobody'}):
        save_office(**wrong)
        check(f'refused: {list(wrong)}', 'Fill in the name of the office' in all_.text and office('count(*)') == '0', all_.text[-300:])
    save_office(address='')
    check('an office without an address can be saved', office("coalesce(address, 'none')") == 'none')
    check('but not used for letters', 'Letters need the name and address' in write('checkLetters', 1).text)
    stale = Browser().login('zl_all').get('/office.xhtml')
    save_office()
    check('the office is saved', 'New letters have these details' in all_.text and office('name') == GOOD['name'] and 'Honiara' in office('address'), all_.text[-300:])
    stale.submit('/office.xhtml', 'office', 'save', files={'logo': ('', b'')}, **(GOOD | {'name': 'Old page'}))
    check('someone with an old page open is told', 'Someone else has changed this' in stale.text and office('name') == GOOD['name'], stale.text[-300:])
    for what, contents in (('text', b'hello'), ('a PDF', b'%PDF-1.4'), ('a broken picture', png(9, 9)[:40]), ('a huge picture', png(5001, 2)), ('a page', b'<svg onload="alert(1)"/>')):
        save_office(files={'logo': ('logo.png', contents)})
        check(f'{what} is refused as a logo', 'PNG or JPG picture' in all_.text and office('logo IS NULL') == 't', all_.text[-300:])
    check('the page says the SOLA logo is used', 'so letters have the SOLA logo' in all_.get('/office.xhtml').text)
    save_office(files={'logo': ('logo.png', png(1600, 400) + b'<script>')})
    kept = bytes.fromhex(office("encode(logo, 'hex')"))
    check('a logo is drawn again, smaller', struct.unpack('>II', kept[16:24]) == (800, 200) and b'script' not in kept)
    check('and shown', 'data:image/png;base64,' in all_.get('/office.xhtml').raw)
    save_office(phone='54321')
    check('other details can change without it', office("phone || (logo IS NOT NULL)") == '54321true')
    check('the history is kept', int(sql("SELECT count(*) FROM system.office_historic WHERE change_user = 'zl_all'")) > 0)

    # What is refused
    view = Browser().login('zl_view').get(list_)
    check('someone who may only look is not offered letters', view.status == 200 and 'produceLetters' not in view.raw)
    only = sql("SELECT count(*) FROM application.email_template WHERE use_code = 'LETTER'") == '1'
    filled = Inputs(work.get(list_).raw).values['notify:heading'] != ''
    check('a standard letter is filled in by itself only if there is one', filled == only, (filled, only))
    shown = Inputs(work.submit(list_, 'notify', 'useLetter', letterTemplate_input='noticeLetter').raw).values
    check('the starter letter is filled in', shown['notify:heading'] == 'Notice about your property: #{property}' and 'Objections can be lodged' in shown['notify:text'], shown)
    check('somebody has to be ticked', 'Tick' in write('checkLetters').text and 'would be produced' not in work.text, work.text[-300:])
    check('the heading and text are needed', 'heading and the text' in write('produceLetters', 1, heading=' ').text and 'heading and the text' in write('produceLetters', 1, text='').text)
    check('an unknown field is refused, even if nobody would get it', 'field that is unknown' in write('checkLetters', 3, text='#{nmae}').text)
    check('so is a field without a value', '"closingDate" has no value here' in write('produceLetters', 1, text='#{closingDate}').text)
    write('produceLetters', 1, user=Browser().login('zl_nodoc'))
    check('producing needs the role to add documents', documents() == 0)
    check('only protected people: no letters', 'nobody to write to' in write('produceLetters', 4, 5, user=all_).text, all_.text[-400:])
    check('only someone without an address: no letters', 'nobody to write to' in write('produceLetters', 3).text)
    check('nothing was kept', documents() == 0)

    # Check and sample
    work.get(list_).submit(list_, 'period', 'save', start_input='01/12/2026', closing_input='29/12/2026')
    write('checkLetters', everyone_input='true')
    check('the check counts', '3 letters would be produced' in work.text and '1 person has no postal address' in work.text and 'L3' in work.text.split('no letter for them: ')[1][:80], work.text[-600:])
    check('and warns of protected people, without names', re.search(r'[12] (person is|people are) left out', work.text) and '1 letter naming all properties' in work.text, work.text[-600:])
    check('not even that of someone this user may not see', 'L4' not in work.text.split('id="notify:people"')[0] and 'L5' not in work.text.split('id="notify:people"')[0])
    write('checkLetters', user=all_, everyone_input='true')
    check('someone cleared for them is told who', re.search(r'Write to them separately: [^|<]*L4, [^|<]*L5\.', all_.text), all_.text[-600:])
    check('and keeps what was typed', Inputs(work.raw).values['notify:heading'] == 'About #{property}' and documents() == 0)
    write('sampleLetter', everyone_input='true')
    check('the sample is a PDF to look at', work.headers['Content-Type'].startswith('application/pdf') and 'inline' in work.headers['Content-Disposition'] and work.bytes.startswith(b'%PDF-'), work.headers)
    check('of one letter, which is not kept', len(pages(work.bytes)) == 1 and documents() == 0)
    write('sampleLetter', heading='')
    check('a mistake is explained there too', "Tick" in work.text or 'heading and the text' in work.text)

    # Producing
    write('produceLetters', 1, 2, heading='Notice: #{property}', text='Dear #{name},\r\nUntil #{closingDate}, job #{job}. #{office}, #{officeContact} <i>x</i>')
    check('the letters are produced', '2 letters produced' in work.text and documents() == 1, work.text[-500:])
    source = sql(f"SELECT source_id FROM application.application_uses_source WHERE application_id = '{job}'")
    about = sql(f"SELECT type_code || '|' || description || '|' || change_user || '|' || (recordation = current_date) FROM source.source WHERE id = '{source}'")
    check('the job says what they are, by whom and when', about == 'notice|2 letters to people to notify, produced by Test zl_work|zl_work|true', about)
    letters = pages(work.get(f'/document?job={job}&source={source}').bytes)
    check('one page for each person', len(letters) == 2, letters)
    first = next((p for p in letters if 'L1' in p), '')
    for what, text in (('name, as it is written', f'Dear {MARK} Māori ’Are’are <b>x</b> L1,'), ('address', '1 Test Street Auki'), ('properties, all in one letter', f'Notice: {", ".join(sorted([lands[0][1], lands[1][1]]))}'), ('closing date', 'Until 29 December 2026'),
                       ('job', f'job {number}'), ('office', 'Trial Tūī Office, 54321, lands@example.org <i>x</i>'), ('letterhead', 'PO Box 1 Honiara'), ('page number', 'Page 1')):
        check(f'the letter has the {what}', text in first, first)
    other = next((p for p in letters if 'L1' not in p), '')
    check('the other letter has nothing of the first', 'L2' in other and lands[1][1] not in other and '1 Test Street' not in other, other)
    check('producing is not serving', sql(f"SELECT count(*) FROM application.notify_attempt WHERE notify_id LIKE '{CODE}%'") == '0' and 'Served so far: 0' in work.get(list_).text)
    write('produceLetters', everyone_input='true', withoutAddress_input='true')
    newest = sql(f"SELECT s.id FROM source.source s JOIN application.application_uses_source u ON u.source_id = s.id WHERE u.application_id = '{job}' AND s.id <> '{source}'")
    all_letters = pages(work.get(f'/document?job={job}&source={newest}').bytes)
    check('everyone, also without an address', len(all_letters) == 4 and any('L3' in p for p in all_letters), all_letters)
    check('but nobody protected', not any('L4' in p or 'L5' in p for p in all_letters))
    check('in the order of the list', [re.search(r'L\d', p).group(0) for p in all_letters] == ['L2', 'L3', 'L6', 'L1'], [re.search(r'L\d', p).group(0) for p in all_letters])
    sixth = next((p for p in all_letters if 'L6' in p), '')
    check('without a property of their own, all of the job are named', all(land[1] in sixth for land in lands), sixth)
    write('produceLetters', 1, user=all_)
    check('someone cleared for protected people gets ordinary letters too', documents() == 3)
    write('produceLetters', 4, user=all_)
    check('but even they cannot put a protected person in the PDF', 'nobody to write to' in all_.text and documents() == 3, all_.text[-400:])
    all_.get('/office.xhtml').submit('/office.xhtml', 'office', 'removeLogo', files={'logo': ('', b'')})
    check('the office can go back to the SOLA logo', office('logo IS NULL') == 't' and write('sampleLetter', 1).bytes.startswith(b'%PDF-'), all_.text[-300:])

    # An organisation: its notices can go to an office holder
    check('the field for the greeting is offered', '#{addressee}' in work.get(list_).text and 'Dear #{addressee}' in shown['notify:text'])
    sql(f"""INSERT INTO address.address (id, description, change_user) VALUES ('{CODE}a7', 'PO Box 7', 'zl');
        INSERT INTO party.party (id, type_code, name, address_id, change_user) VALUES ('{CODE}p7', 'nonNaturalPerson', '{MARK} L7', '{CODE}a7', 'zl');
        INSERT INTO application.notify (id, service_id, party_id, change_user) VALUES ('{CODE}p7', '{notify}', '{CODE}p7', 'zl');
        INSERT INTO application.notify_property (notify_id, ba_unit_id, change_user) VALUES ('{CODE}p7', '{lands[0][0]}', 'zl')""")
    ministry, person_ = (f'/notify.xhtml?task={notify}&id={CODE}p{i}' for i in (7, 1))
    title = lambda table: sql(f"SELECT coalesce(addressee, 'none') FROM {table} WHERE id = '{CODE}p7'")
    fill = lambda user, page=ministry, **f: user.get(page).submit(page, 'person', 'save', **f)
    sample = lambda n=7: pages(write('sampleLetter', n, text='Dear #{addressee}, about #{name}').bytes)[0]
    check('the check names an organisation without one', f'1 letter is addressed to an organisation, not to an office holder such as the Permanent Secretary: {MARK} L7.' in write('checkLetters', 7).text, work.text[-600:])
    check('but not a person', 'office holder such as' not in write('checkLetters', 1).text)
    check('then the greeting is the name', f'Dear {MARK} L7, about {MARK} L7' in sample())
    check('a person has no such field', 'usualAddressee' not in work.get(person_).raw and 'usualAddressee' in work.get(ministry).raw)
    old = Browser().login('zl_work').get(ministry)
    fill(work, usualAddressee=' The Permanent Secretary ')
    check('it is saved with the organisation', title('party.party').strip() == 'The Permanent Secretary' and title('application.notify') == 'none', work.text[-300:])
    check('the history of the organisation is kept', sql(f"SELECT count(*) FROM party.party_historic WHERE id = '{CODE}p7'") == '1')
    old.submit(ministry, 'person', 'save', usualAddressee='Old page')
    check('someone with an old page open is told', 'Someone else has changed this' in old.text and title('party.party').strip() == 'The Permanent Secretary', old.text[-300:])
    page = sample()
    check('the letter is addressed to the office holder', f'The Permanent Secretary {MARK} L7 PO Box 7' in page, page)
    check('and greets them without "The"', f'Dear Permanent Secretary, about {MARK} L7' in page, page)
    check('the check has nothing to say then', 'office holder such as' not in write('checkLetters', 7).text)
    fill(work, thisAddressee='Commissioner of Lands')
    page = sample()
    check('one notice can go to another', f'Commissioner of Lands {MARK} L7 PO Box 7' in page and 'Permanent Secretary' not in page and title('party.party').strip() == 'The Permanent Secretary', page)
    sql(f"INSERT INTO administrative.rrr (id, ba_unit_id, nr, type_code, status_code, transaction_id, change_user) SELECT '{CODE}r', ba_unit_id, '{CODE}', type_code, 'current', transaction_id, 'zl' FROM administrative.rrr WHERE status_code = 'current' LIMIT 1; INSERT INTO administrative.party_for_rrr (rrr_id, party_id, change_user) VALUES ('{CODE}r', '{CODE}p7', 'zl')")
    check('the organisation now holds a right', sql(f"SELECT party.is_rightholder('{CODE}p7')") == 't')
    check('then its record needs the role for right holders', 'You do not have the role to change it for all notices' in work.get(ministry).text)
    fill(work, usualAddressee='Forced', thisAddressee='The Registrar')
    check('so only the notice can be changed', title('party.party').strip() == 'The Permanent Secretary' and title('application.notify') == 'The Registrar', work.text[-300:])
    fill(all_, usualAddressee='The Director General', thisAddressee='')
    check('with the role both can', title('party.party') == 'The Director General' and title('application.notify') == 'none', all_.text[-300:])
    add = f'/notify.xhtml?task={notify}'
    work.get(add).submit(add, 'person', 'save', organisation_input='true', name=MARK, lastName='', addressee='The Registrar General')
    work.get(add).submit(add, 'person', 'save', organisation_input='false', name=MARK, lastName='L8', addressee='The Registrar General')
    check('a new organisation can have one, a person not', sql(f"SELECT string_agg(type_code, ',') FROM party.party WHERE name = '{MARK}' AND addressee = 'The Registrar General'") == 'nonNaturalPerson', work.text[-300:])

    # Standard letters
    codes = '/code-lists.xhtml?list=EMAIL_TEMPLATE'
    all_.get(codes).submit(codes, 'codes', 'save', name='zl letter', code=CODE, use_input='LETTER', subject='H', message='T')
    check('a standard letter can be added', sql(f"SELECT use_code FROM application.email_template WHERE code = '{CODE}'") == 'LETTER', all_.text[-300:])
    found = re.search(r'<select[^>]*name="notify:letterTemplate_input".*?</select>', work.get(list_).raw, re.S).group(0)
    emails = re.search(r'<select[^>]*name="notify:template_input".*?</select>', work.raw, re.S)
    check('it is offered for letters, not emails', 'zl letter' in found and (not emails or 'zl letter' not in emails.group(0)))
    sql(f"UPDATE application.service SET status_code = 'completed' WHERE id = '{notify}'")
    check('on a completed task letters are not offered', 'produceLetters' not in work.get(list_).raw)
finally:
    restore = OLD_OFFICE and f"INSERT INTO system.office SELECT * FROM json_populate_record(NULL::system.office, '{OLD_OFFICE}');"
    sql(f"""DELETE FROM administrative.party_for_rrr WHERE rrr_id = '{CODE}r'; DELETE FROM administrative.rrr WHERE id = '{CODE}r'; ALTER TABLE system.office DISABLE TRIGGER USER; DELETE FROM system.office; {restore} ALTER TABLE system.office ENABLE TRIGGER USER; DELETE FROM system.office_historic WHERE change_time_valid_until >= '{STARTED}'; DELETE FROM application.email_template WHERE code = '{CODE}';
        CREATE TEMP TABLE j AS SELECT id, contact_person_id p FROM application.application WHERE description = '{MARK}';
        CREATE TEMP TABLE d AS SELECT source_id id FROM application.application_uses_source WHERE application_id IN (SELECT id FROM j); CREATE TEMP TABLE f AS SELECT ext_archive_id id FROM source.source WHERE id IN (SELECT id FROM d);
        CREATE TEMP TABLE who AS SELECT p AS id FROM j WHERE p IS NOT NULL UNION SELECT id FROM party.party WHERE name LIKE '{MARK}%';
        CREATE TEMP TABLE a AS SELECT address_id id FROM party.party WHERE id IN (SELECT id FROM who) AND address_id IS NOT NULL UNION SELECT id FROM address.address WHERE id LIKE '{CODE}%';
        DELETE FROM application.application_property WHERE application_id IN (SELECT id FROM j); DELETE FROM application.service WHERE application_id IN (SELECT id FROM j); DELETE FROM application.application WHERE id IN (SELECT id FROM j);
        DELETE FROM source.source WHERE id IN (SELECT id FROM d); DELETE FROM document.document WHERE id IN (SELECT id FROM f); DELETE FROM party.party WHERE id IN (SELECT id FROM who); DELETE FROM address.address WHERE id IN (SELECT id FROM a)""")
    clean()
finish()

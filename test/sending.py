#!/usr/bin/env python3
"""Tests the mail account, sending notices by email, and the warning when the objections task is completed with objections unsettled.
Needs the trial mail server ("--profile testmail"), which keeps every email and refuses addresses outside example.org. Everything it creates is removed.
Usage: sending.py <base url> <command that runs psql on the trial database> <address of the mail server's page> <its container> <file with its password>"""
import json
import time
from trial import *

MARK = 'zm test ' + secrets.token_hex(4)
CODE = 'zm' + secrets.token_hex(4)
MAIL, BOX = sys.argv[3:5]
SECRET = open(sys.argv[5]).read().strip()
WORK = ['ApplnView', 'ApplnEdit', 'StartService', 'CompleteService', 'RevertService', 'slNotify', 'slObjection', 'PartySave', 'PartySearch']
make_users({'zm_all': ('true', None), 'zm_work': ('true', WORK), 'zm_view': ('true', ['ApplnView'])})
sql("CREATE TEMP TABLE old AS SELECT * FROM system.setting WHERE name LIKE 'email-%'")
PDF = b'%PDF-1.4 test ' + CODE.encode()


def one(columns, table, where):
    return sql(f'SELECT {columns} FROM application.{table} WHERE {where}')


def row(user, text):
    return next((r for r in re.findall(r'<tr[^>]*>.*?</tr>', user.raw, re.S) if text in unescape(r)), '')


def button(user, text, label):
    found = re.search(r'<button[^>]*name="[^":]+:([^"]+)"[^>]*>(?:(?!</button>).)*?>%s<' % label, row(user, text), re.S)
    return found and found.group(1)


def press(user, form, text, label, path):
    name = button(user, text, label)
    return name and user.submit(path, form, name)


def ticks(user, *numbers):
    return {re.search(r'name="notify:(people:\d+:tick)"', row(user, f'P{n}')).group(1): 'on' for n in numbers}


def send(user, *numbers, **fields):
    user.get(list_)
    return user.submit(list_, 'notify', 'send', **({'subject': 'Notice', 'message': 'Text'} | fields | ticks(user, *numbers)))


def result(n):
    return one("string_agg(result_code, ',' ORDER BY change_time)", 'notify_attempt', f"notify_id = '{people[n - 1]}'")


def wait(done, seconds=30):
    end = time.time() + seconds
    while time.time() < end:
        if done():
            return True
        time.sleep(.5)
    return False


def api(path):
    with urllib.request.urlopen(f'{MAIL}/api/v1/{path}', timeout=10) as answer:
        return answer.read()


def mails(n):
    found = json.loads(api(f'search?query=to:{CODE}{n}@example.org'))['messages']
    return [json.loads(api('message/' + m['ID'])) for m in found]


def switch(value):
    all_.get('/settings.xhtml')
    return all_.submit('/settings.xhtml', 'settings', 'saveEmail', emailOn_input=value)


def account(**fields):
    all_.get('/settings.xhtml')
    return all_.submit('/settings.xhtml', 'account', 'save', **fields)


def test_mail(to):
    all_.get('/settings.xhtml')
    return all_.submit('/settings.xhtml', 'test', 'send', testAddress=to).text


saved = lambda name: sql(f"SELECT vl FROM system.setting WHERE name = 'email-{name}'")

try:
    all_ = Browser().login('zm_all')
    for code in ('slNotify', 'slObjection'):
        (all_.get('/job-edit.xhtml') if code == 'slNotify' else all_).submit('/job-edit.xhtml', 'job', 'addTask', task_input=code)
    all_.submit('/job-edit.xhtml', 'job', 'save', description=MARK, name='Zed', lastName='Email', address='1 Test Street', gender_input='female')
    job = all_.url.split('id=')[-1]
    number = one('nr', 'application', f"id = '{job}'")
    notify, objections = [one('id', 'service', f"application_id = '{job}' AND request_type_code = '{c}'") for c in ('slNotify', 'slObjection')]
    path, list_, olist = f'/job.xhtml?id={job}', f'/notify-list.xhtml?task={notify}', f'/objection-list.xhtml?task={objections}'
    if one('assignee_id', 'application', f"id = '{job}'") == '':
        all_.get(path).submit(path, 'tasks', 'assign')
    work = Browser().login('zm_work')
    for name in ('Notifications', 'Objections'):
        press(work.get(path), 'tasks', 'Manage ' + name, 'Start', path)
    doc = CODE + 'doc'
    sql(f"""INSERT INTO document.document (id, nr, extension, body, change_user) VALUES ('{doc}', '{CODE}', 'pdf', decode('{PDF.hex()}', 'hex'), 'zm');
        INSERT INTO source.source (id, la_nr, type_code, recordation, reference_nr, ext_archive_id, change_user) VALUES ('{doc}', '{doc}', 'notice', now(), '{MARK}', '{doc}', 'zm'),
            ('{doc}x', '{doc}x', 'notice', now(), '{MARK}', NULL, 'zm');
        INSERT INTO application.application_uses_source (application_id, source_id, change_user) VALUES ('{job}', '{doc}', 'zm'), ('{job}', '{doc}x', 'zm');
        INSERT INTO party.party (id, type_code, name, last_name, email, change_user) SELECT '{CODE}p' || i, CASE i WHEN 2 THEN 'nonNaturalPerson' ELSE 'naturalPerson' END, '{MARK}', CASE i WHEN 1 THEN 'P1 <b>Tūī</b> #{{job}}' ELSE 'P' || i END,
            CASE i WHEN 3 THEN NULL WHEN 4 THEN 'not an address' WHEN 5 THEN '{CODE}5@refused.example' ELSE '{CODE}' || i || '@example.org' END, 'zm' FROM generate_series(1, 7) i;
        INSERT INTO application.notify (id, service_id, party_id, change_user) SELECT id, '{notify}', id, 'zm' FROM party.party WHERE name = '{MARK}';
        UPDATE party.party SET addressee = 'The Permanent Secretary' WHERE id = '{CODE}p2'""")
    people = [f'{CODE}p{i}' for i in range(1, 8)]
    pages = [f'/notify.xhtml?task={notify}&id={p}' for p in people]
    queued = lambda: sql(f"SELECT count(*) FROM system.email WHERE recipient LIKE '{CODE}%'")

    # The switch
    check('only those who manage the settings can switch it', Browser().login('zm_work').get('/settings.xhtml').status == 403)
    all_.get('/settings.xhtml')
    sql("DELETE FROM system.setting WHERE name LIKE 'email-server-%' OR name LIKE 'email-sender-%'; UPDATE system.setting SET vl = '0' WHERE name = 'email-enable-email-service'")
    switch('true')
    check('sending cannot be switched on without a mail account', 'Fill in and save the mail account first' in all_.text and saved('enable-email-service') == '0', all_.text[-300:])
    check('nor can it be tested', 'No mail account is filled in' in test_mail(CODE + 't@example.org'))
    good = dict(host='mail', port='1025', security_input='NONE', senderAddress='sola@example.org', senderName='Lands Tūī', user='sola')
    for wrong in ({'host': ''}, {'host': 'a b'}, {'port': '0'}, {'port': '70000'}, {'senderAddress': 'nobody'}):
        account(**(good | {'password': SECRET} | wrong))
        check(f'refused: {wrong}', 'Fill in the mail server, its port' in all_.text and saved('server-host') == '', all_.text[-300:])
    account(**good)
    check('a user needs a password', 'Type the password' in all_.text and saved('server-host') == '')
    account(**good, password='wrong ' + CODE)
    check('the account is saved', 'The mail account is saved' in all_.text and saved('server-host') == 'mail', all_.text[-300:])
    check('a wrong password is reported by the test', 'was not sent: 5' in test_mail(CODE + 't@example.org'), all_.text[-300:])
    account(**good, password=SECRET)
    check('with the right one it is sent', 'accepted the test email' in test_mail(CODE + 't@example.org') and len(mails('t')) == 1, all_.text[-300:])
    check('a refused address is reported', 'was not sent: 5' in test_mail('a@refused.example'))
    check('the password is encrypted, and never on the page', saved('server-password').startswith('v1:') and SECRET not in sql('SELECT string_agg(vl, chr(10)) FROM system.setting') and SECRET not in all_.get('/settings.xhtml').raw
          and saved('server-password') not in all_.raw and 'Password (saved' in all_.text)
    account(senderName='Lands Office')
    check('other details can be changed without it', saved('sender-name') == 'Lands Office' and 'accepted' in test_mail(CODE + 't@example.org'), all_.text[-300:])
    account(host='elsewhere.example')
    check('but it cannot be sent to another server', 'Type the password' in all_.text and saved('server-host') == 'mail')
    account(security_input='STARTTLS', password=SECRET)
    check('without the encryption asked for, nothing is sent', 'STARTTLS is required' in test_mail(CODE + 't@example.org') and len(mails('t')) == 2, all_.text[-300:])
    account(**good, password=SECRET)
    switch('false')
    check('it can be switched off', sql("SELECT vl FROM system.setting WHERE name = 'email-enable-email-service'") == '0')
    check('then sending is not offered', 'notify:send' not in work.get(list_).raw and 'not sent from here' in work.text)
    switch('true')
    check('and switched on', sql("SELECT vl FROM system.setting WHERE name = 'email-enable-email-service'") == '1' and 'notify:send' in work.get(list_).raw)

    flip = lambda value: sql(f"UPDATE system.setting SET vl = '{value}' WHERE name = 'email-enable-email-service'")
    flip(0)
    check('a change made in the database counts at once', 'notify:send' not in work.get(list_).raw)
    flip(1)
    check('in both directions', 'notify:send' in work.get(list_).raw)

    # What is refused
    work.submit(list_, 'notify', 'send', subject='S', message='M')
    check('somebody has to be ticked', 'Tick' in work.text and queued() == '0', work.text[-300:])
    send(work, 2, message='')
    check('the message is needed, and what was typed is kept', 'Fill in the subject and the message' in work.text and Inputs(work.raw).values['notify:subject'] == 'Notice' and queued() == '0')
    send(work, 2, message='Dear #{nmae}')
    check('an unknown field is refused', 'field that is unknown' in work.text and queued() == '0', work.text[-300:])
    send(work, 1, 2, message='Until #{closingDate}')
    check('so is a field without a value, for everybody', '"closingDate" has no value here' in work.text and queued() == '0' and result(1) == '')
    send(work, 2, attachment_input=doc + 'x')
    check('a document without a file is refused', 'no file that can be sent' in work.text and queued() == '0', work.text[-300:])
    send(work, 2, attachment_input='not-offered')
    check('so is a document of another job', queued() == '0' and result(2) == '')
    view = Browser().login('zm_view').get(list_)
    check('someone who may only look is not offered it', view.status == 200 and 'notify:send' not in view.raw)

    # Sending
    work.get(list_).submit(list_, 'period', 'save', start_input='01/12/2026', closing_input='29/12/2026')
    send(work, 1, 2, 3, 4, subject='Notice for job #{job}', message='Dear #{name},\r\n<i>Objections</i> close on #{closingDate}. For #{addressee}.', attachment_input=doc)
    check('the user is told what happens', '2 emails will be sent shortly' in work.text and 'no valid email address: ' in work.text, work.text[-600:])
    warned = re.search(r'no valid email address: (.*?)\.', work.text).group(1)
    check('and who has no address', 'P3' in warned and 'P4' in warned and 'P2' not in warned, warned)
    check('nothing is recorded for those', result(3) == result(4) == '')
    check('it is sent within half a minute', wait(lambda: result(1) == result(2) == 'sent'), result(1) + result(2))
    first = mails(1)
    check('each person gets one email', len(first) == 1 and len(mails(2)) == 1, len(first))
    check('an organisation is greeted by its office holder', 'For Permanent Secretary.' in sql(f"SELECT notes FROM application.notify_attempt WHERE notify_id = '{CODE}p2'"))
    mail = first[0]
    check('from the address set up, to the person only', mail['From']['Address'] == 'sola@example.org' and mail['From']['Name'] == 'Lands Tūī' and [t['Address'] for t in mail['To']] == [CODE + '1@example.org'] and not mail['Cc'] and not mail['Bcc'], mail['To'])
    check('the subject is filled in', mail['Subject'] == f'Notice for job {number}', mail['Subject'])
    check('the text too, and nothing in it runs as page code', f'Dear {MARK} P1 &lt;b&gt;Tūī&lt;/b&gt; #{{job}},<br' in mail['HTML'] and '&lt;i&gt;Objections&lt;/i&gt; close on 29 December 2026.' in mail['HTML'], mail['HTML'])
    check('the document is attached', len(mail['Attachments']) == 1 and mail['Attachments'][0]['FileName'].endswith('.pdf') and api(f"message/{mail['ID']}/part/{mail['Attachments'][0]['PartID']}") == PDF, mail['Attachments'])
    check('it has left the queue', queued() == '0')
    kept = one("method_code || '|' || address_used || '|' || served_by || '|' || change_user || '|' || notes", 'notify_attempt', f"notify_id = '{people[0]}'")
    check('what was sent, where and by whom is kept', all(t in kept for t in (f'email|{CODE}1@example.org|Test zm_work|mailer|Subject: Notice for job {number}', 'Attached: document-', '<i>Objections</i> close on 29 December 2026.')), kept)
    check('the history has the waiting entry', one('result_code || change_user', 'notify_attempt_historic', f"notify_id = '{people[0]}'") == 'waitingzm_work')
    check('the list shows it', 'Sent, result not known yet: Email' in row(work.get(list_), 'P2'))
    check('it does not count as served', 'Served so far: 0' in work.text)
    press(work.get(pages[1]), 'service', 'Notice for job', 'Change', pages[1])
    work.submit(pages[1], 'service', 'save', result_input='served', proof_input='deliveryReport')
    check('the result can be recorded later', result(2) == 'served', work.text[-300:])

    # An address the mail server refuses
    send(work, 5)
    check('an address that is refused is given up at once', wait(lambda: result(5) == 'notSent') and queued() == '0', result(5))
    check('with the reason the mail server gave', 'Not sent: 5' in row(work.get(pages[4]), 'Email') and 'Not sent: Email' in row(work.get(list_), 'P5'), one('notes', 'notify_attempt', f"notify_id = '{people[4]}'"))

    # The mail server cannot be reached
    subprocess.run(['docker', 'stop', '-t', '1', BOX], check=True, capture_output=True)
    send(work, 6, 7)
    check('the emails wait', result(6) == result(7) == 'waiting' and queued() == '2')
    send(work, 6)
    check('pressing it again does not send it twice', 'one is still waiting' in work.text and queued() == '2', work.text[-300:])
    check('the settings say why', wait(lambda: 'could not be reached' in all_.get('/settings.xhtml').text, 25), all_.text[-400:])
    check('that is not counted as an attempt', sql(f"SELECT string_agg(attempt::text, ',') FROM system.email WHERE recipient LIKE '{CODE}%'") == '1,1')
    work.get(pages[5])
    check('an email that waits cannot be changed', button(work, 'Waiting to be sent', 'Change') is None and button(work, 'Waiting to be sent', 'Delete') is not None)
    stale = Browser().login('zm_work').get(pages[6])
    press(work, 'service', 'Waiting to be sent', 'Delete', pages[5])
    check('but it can be taken back', result(6) == '' and queued() == '1', work.text[-300:])
    subprocess.run(['docker', 'start', BOX], check=True, capture_output=True)
    check('when the server is back the rest is sent', wait(lambda: result(7) == 'sent') and len(mails(7)) == 1, result(7))
    check('and the one taken back is not', mails(6) == [])
    press(stale, 'service', 'Waiting to be sent', 'Delete', pages[6])
    check('an email sent meanwhile cannot be taken back', result(7) == 'sent' and 'Someone else has changed this' in stale.text, stale.text[-300:])

    # A temporary refusal
    trouble = lambda chance: urllib.request.urlopen(urllib.request.Request(f'{MAIL}/api/v1/chaos', json.dumps({'Recipient': {'ErrorCode': 451, 'Probability': chance}}).encode(), {'Content-Type': 'application/json'}, method='PUT'), timeout=10)
    queue = lambda what: sql(f"SELECT {what} FROM system.email WHERE recipient = '{CODE}6@example.org'")
    trouble(100)
    send(work, 6)
    check('after a temporary refusal the email waits for a second attempt', wait(lambda: queue('attempt') == '2') and result(6) == 'waiting', queue('attempt') + result(6))
    check('a minute later, with the reason kept', queue("time_to_send - now() BETWEEN interval '20 s' AND interval '61 s' AND error LIKE '%451%'") == 't', queue('time_to_send, now(), error'))
    sql(f"UPDATE system.email SET attempt = 3, time_to_send = now() WHERE recipient = '{CODE}6@example.org'")
    check('later attempts are further apart', wait(lambda: queue('attempt') == '4') and queue("time_to_send - now() BETWEEN interval '119 min' AND interval '120 min'") == 't', queue('attempt, time_to_send, now()'))
    sql(f"UPDATE system.email SET attempt = 5, time_to_send = now() WHERE recipient = '{CODE}6@example.org'")
    check('after the fifth it is given up, and shown as not sent', wait(lambda: result(6) == 'notSent') and queue('id') == '' and '451' in one('notes', 'notify_attempt', f"notify_id = '{people[5]}'"), result(6))
    trouble(0)

    # Completing with objections unsettled
    sql(f"INSERT INTO application.objection (id, service_id, nr, status_code, lodged_date, change_user) SELECT '{CODE}o' || i, '{objections}', 'zm' || i, CASE i WHEN 3 THEN 'resolved' ELSE 'lodged' END, now(), 'zm' FROM generate_series(1, 3) i")
    press(work.get(path), 'tasks', 'Manage Objections', 'Complete', path)
    check('completing with objections unsettled is allowed', one('status_code', 'service', f"id = '{objections}'") == 'completed')
    check('with a warning', 'not settled yet: 2 of 3.' in work.text and 'ui-messages-warn' in work.raw, work.text[-500:])
    press(work, 'tasks', 'Manage Objections', 'Reopen', path)
    sql(f"UPDATE application.objection SET status_code = CASE id WHEN '{CODE}o1' THEN 'withdrawn' ELSE 'closed' END WHERE service_id = '{objections}'")
    check('reopened', one('status_code', 'service', f"id = '{objections}'") == 'pending' and 'not settled' not in work.get(path).text)
    press(work, 'tasks', 'Manage Objections', 'Complete', path)
    check('without one if all are settled', one('status_code', 'service', f"id = '{objections}'") == 'completed' and 'not settled' not in work.text, work.text[-300:])
finally:
    subprocess.run(['docker', 'restart', '-t', '1', BOX], capture_output=True)  # also ends the trouble made above
    sql(f"""DELETE FROM system.setting WHERE name LIKE 'email-%'; INSERT INTO system.setting SELECT * FROM old; DELETE FROM system.email WHERE recipient LIKE '{CODE}%';
        CREATE TEMP TABLE j AS SELECT id, contact_person_id p FROM application.application WHERE description = '{MARK}';
        CREATE TEMP TABLE who AS SELECT p AS id FROM j WHERE p IS NOT NULL UNION SELECT id FROM party.party WHERE name = '{MARK}';
        CREATE TEMP TABLE a AS SELECT address_id id FROM party.party WHERE id IN (SELECT id FROM who) AND address_id IS NOT NULL;
        DELETE FROM application.service WHERE application_id IN (SELECT id FROM j); DELETE FROM source.source WHERE reference_nr = '{MARK}'; DELETE FROM document.document WHERE id LIKE '{CODE}%';
        DELETE FROM application.application WHERE id IN (SELECT id FROM j); DELETE FROM party.party WHERE id IN (SELECT id FROM who); DELETE FROM address.address WHERE id IN (SELECT id FROM a)""")
    clean()
finish()

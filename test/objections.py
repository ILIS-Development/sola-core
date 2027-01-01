#!/usr/bin/env python3
"""Tests that an objection is about one property, the right holders of that property, the objector's other properties, and finding a property.
It makes its own properties and people, and removes them. Usage: objections.py <base url> <command that runs psql on the trial database> ..."""
from trial import *

CODE = 'zo' + secrets.token_hex(4)
MARK = 'zo test ' + CODE
WORK = ['ApplnView', 'ApplnEdit', 'StartService', 'CompleteService', 'slObjection', 'slNotify', 'PartySave', 'PartySearch']
make_users({'zo_all': ('true', None), 'zo_work': ('true', WORK), 'zo_view': ('true', ['ApplnView'])})
P = {n: f'{CODE}p{n}' for n in range(1, 8)}
WHO = {k: CODE + k for k in ('ann', 'ann2', 'bob', 'len', 'hid', 'sec')}


def one(columns, table, where):
    return sql(f'SELECT {columns} FROM application.{table} WHERE {where}')


def rows(user, *texts):
    return [r for r in re.findall(r'<tr[^>]*>.*?</tr>', user.raw, re.S) if all(t in unescape(r) for t in texts)]


def about(objection):
    return one("coalesce(string_agg(ba_unit_id, ','), '')", 'objection_property', f"objection_id = '{objection}'")


def part(user, start, end):
    """The text of the page from one heading to another."""
    return user.text[user.text.index(start):].split(end)[0] if start in user.text else ''


def last(task):
    return one('id', 'objection', f"service_id = '{task}' ORDER BY change_time DESC LIMIT 1")


def make_job(*numbers):
    for code in ('slNotify', 'slObjection'):
        (all_.get('/job-edit.xhtml') if code == 'slNotify' else all_).submit('/job-edit.xhtml', 'job', 'addTask', task_input=code)
    for n in numbers:
        all_.submit('/job-edit.xhtml', 'job', 'addProperty', firstPart=CODE, lastPart=str(n))
    all_.submit('/job-edit.xhtml', 'job', 'save', description=MARK, name='Zed', lastName='Objections', address='1 Test Street', gender_input='female', email=f'{CODE}@example.org')
    job = all_.url.split('id=')[-1]
    path = f'/job.xhtml?id={job}'
    if one('assignee_id', 'application', f"id = '{job}'") == '':
        all_.get(path).submit(path, 'tasks', 'assign')
    for name in ('Manage Notifications', 'Manage Objections'):
        r = rows(work.get(path), name)[0]
        work.submit(path, 'tasks', re.search(r'name="tasks:([^"]+)"[^>]*>(?:(?!</button>).)*?>Start<', r, re.S).group(1))
    return [one('id', 'service', f"application_id = '{job}' AND request_type_code = '{c}'") for c in ('slNotify', 'slObjection')]


try:
    sql(f"""INSERT INTO address.address (id, description, change_user) VALUES ('{CODE}a', '9 Other Road', 'zo');
        INSERT INTO party.party (id, type_code, name, last_name, address_id, redact_code, classification_code, change_user) VALUES
            ('{WHO['ann']}', 'naturalPerson', 'Ann', '{CODE} Owner', NULL, NULL, NULL, 'zo'), ('{WHO['ann2']}', 'naturalPerson', ' ANN', '{CODE}  owner', '{CODE}a', NULL, NULL, 'zo'),
            ('{WHO['bob']}', 'naturalPerson', 'Bob', '{CODE} Owner', NULL, NULL, NULL, 'zo'), ('{WHO['len']}', 'nonNaturalPerson', 'Len <b>{CODE}</b> Ltd', NULL, NULL, NULL, NULL, 'zo'),
            ('{WHO['hid']}', 'naturalPerson', 'Hidden{CODE}', 'Person', NULL, '05SEC_TopSecret', NULL, 'zo'), ('{WHO['sec']}', 'naturalPerson', 'Secret{CODE}', 'Person', NULL, NULL, '05SEC_TopSecret', 'zo');
        INSERT INTO administrative.ba_unit (id, name_firstpart, name_lastpart, status_code, classification_code, change_user)
            SELECT '{CODE}p' || i, '{CODE}', i, CASE i WHEN 6 THEN 'historic' ELSE 'current' END, CASE i WHEN 4 THEN '05SEC_TopSecret' END, 'zo' FROM generate_series(1, 7) i;
        CREATE TEMP TABLE h (n int, who text, kind text, prim boolean, share int);
        INSERT INTO h VALUES (1, 'ann', 'ownership', true, 1), (1, 'bob', 'ownership', true, 2), (1, 'len', 'lease', false, NULL), (2, 'ann', 'ownership', true, NULL), (3, 'ann2', 'ownership', true, NULL),
            (4, 'ann', 'ownership', true, NULL), (5, 'hid', 'ownership', true, NULL), (5, 'sec', 'lease', false, NULL), (6, 'ann', 'ownership', true, NULL), (7, 'bob', 'ownership', true, NULL);
        INSERT INTO administrative.rrr (id, ba_unit_id, nr, type_code, status_code, is_primary, transaction_id, change_user)
            SELECT DISTINCT '{CODE}r' || n || kind, '{CODE}p' || n, '{CODE}' || n || left(kind, 1), kind, CASE n WHEN 6 THEN 'historic' ELSE 'current' END, prim, (SELECT min(id) FROM transaction.transaction), 'zo' FROM h;
        INSERT INTO administrative.rrr_share (rrr_id, id, nominator, denominator, change_user) SELECT '{CODE}r1ownership', '{CODE}s' || share, share, 3, 'zo' FROM h WHERE share IS NOT NULL;
        INSERT INTO administrative.party_for_rrr (rrr_id, party_id, share_id, change_user) SELECT '{CODE}r' || n || kind, '{CODE}' || who, '{CODE}s' || share, 'zo' FROM h""")
    all_, work, view = [Browser().login('zo_' + u) for u in ('all', 'work', 'view')]
    notify, task = make_job(1)
    new, olist = f'/objection.xhtml?task={task}', f'/objection-list.xhtml?task={task}'
    page = lambda o: f'{new}&id={o}'
    save = lambda user, path, **f: user.submit(path, 'objection', 'save', **({'lodged_input': '01/12/2026'} | f))

    # The property
    work.get(new)
    start = Inputs(work.raw).values
    check('the only property of the job is chosen already', start['objection:property_input'] == P[1], start)
    cancel = re.search(r'<a id="objection:cancel"[^>]* href="([^"]+)"[^>]*>Cancel</a>', work.raw)
    back = cancel and Browser.get(work, unescape(cancel.group(1))[len('/sola'):])
    check('Cancel goes back to the list, and nothing is saved', back and 'Record an objection' in back.text and one('count(*)', 'objection', f"service_id = '{task}'") == '0', cancel)
    work.get(new)
    held = part(work, 'Owner or right holder', 'Objector, for all')
    check('its owners are shown, with shares', rows(work, 'Ann', '1/3') and rows(work, 'Bob', '2/3'), held)
    check('and other right holders, after the owners, as plain text', rows(work, 'Len <b>', 'Lease') and '<b>' + CODE not in work.raw and held.index('Bob') < held.index('Len'), held)
    save(work, new, property_input='')
    check('an objection needs a property', 'Choose the property the objection is about' in work.text and one('count(*)', 'objection', f"service_id = '{task}'") == '0', work.text[-300:])
    save(work.get(new), new, nr='ZO 1', objector_input=WHO['ann'])
    first = last(task)
    check('it is saved with its property and its objector at once', about(first) == P[1] and one('party_id', 'objection_party', f"objection_id = '{first}'") == WHO['ann'], work.text[-300:])
    check('the list shows the property', rows(work.get(olist), 'ZO 1', f'{CODE} 1'))
    work.get(page(first))
    check('the page says for whom the objector acts', 'acts for all owners' in work.text)

    # Other properties of the objector
    others = part(work, 'Other properties of the objector', 'Requests for information')
    check('those under the same record are shown', rows(work, f'{CODE} 2', 'Same person record'), others)
    check('those under the same name too, to be checked, with the address', rows(work, f'{CODE} 3', 'Same name, please check: 9 Other Road'), others)
    check('a protected property is not, nor a historic one, nor this one', all(f'{CODE} {n}' not in others for n in (1, 4, 6, 7)), others)
    check('nothing of this is added to the objection', about(first) == P[1])
    check('someone cleared for it sees the protected one', f'{CODE} 4' in part(all_.get(page(first)), 'Other properties of the objector', 'Requests for information'))
    link = re.search(r'href="[^"]*(/objection\.xhtml\?[^"]*property=' + P[2] + '[^"]*)"', work.raw)
    path2 = unescape(link.group(1)) if link else ''
    check('an objection can be started from there', link)
    work.get(path2)
    check('with that property and the same objector', Inputs(work.raw).values['objection:property_input'] == P[2] and 'as in the objection this was started from' in work.text and 'objection:objector_input' not in work.raw)
    save(work, path2, nr='ZO 2')
    second = last(task)
    check('which is saved as a separate one', second != first and about(second) == P[2] and about(first) == P[1] and one('party_id', 'objection_party', f"objection_id = '{second}'") == WHO['ann'], work.text[-300:])
    check('the first one then links to it', rows(work.get(page(first)), f'{CODE} 2', 'Objection ZO 2'))

    # Right holders as objectors
    def add(user, name):
        b = re.search(r'name="objection:([^"]+)"[^>]*>(?:(?!</button>).)*?>Add as objector<', (rows(user, name, 'Add as objector') or [''])[0], re.S)
        return b and user.submit(page(first), 'objection', b.group(1))
    check('an owner who is the objector is not offered again', rows(work, 'Ann', '1/3') and not rows(work, 'Ann', 'Add as objector'))
    add(work, 'Bob')
    check('another right holder is added with one press', one('count(*)', 'objection_party', f"objection_id = '{first}'") == '2' and about(first) == P[1], work.text[-300:])

    # Finding a property that is not on the job
    work.get(new).submit(new, 'objection', 'findProperty', propertySearch=f'{CODE} 7'.upper(), description='Typed')
    found = Inputs(work.raw).values
    check('the only one found is chosen, and what was typed is kept', found['objection:property_input'] == P[7] and 'and chosen' in work.text and found['objection:description'].strip() == 'Typed', found)
    check('with its owner to choose as objector', WHO['bob'] in work.raw and '1/3' not in work.text)
    save(work, new, nr='ZO 3', objector_input=WHO['bob'])
    check('it can be saved', about(last(task)) == P[7], work.text[-300:])
    work.get(new).submit(new, 'objection', 'findProperty', propertySearch=f'bob {CODE}')
    check('it is found by an owner too', '2 found and added' in work.text and f'{CODE} 1, Ann {CODE} Owner and 1 more' in work.text, work.text[-300:])
    for text, why in ((f'{CODE} 4', 'a protected property'), (f'Hidden{CODE}', 'a protected owner'), (f'{CODE} 6', 'a historic property'), ('x', 'one letter')):
        work.get(new).submit(new, 'objection', 'findProperty', propertySearch=text)
        check(f'not found: {why}', 'Nothing found' in work.text, work.text[-300:])
    work.get(new).submit(new, 'objection', 'findProperty', propertySearch=f'{CODE} 5')
    check('a protected owner has no name there', rows(work, 'Restricted', 'Owner') and 'Hidden' not in work.text and WHO['hid'] not in work.raw, part(work, 'Owner or right holder', 'Objector, for'))
    check('someone with a higher classification is not listed', 'Secret' not in work.text and WHO['sec'] not in work.raw)
    save(work.get(new), new, property_input=P[4])
    check('a property that was not offered is refused', one('count(*)', 'objection_property', f"ba_unit_id = '{P[4]}'") == '0')

    # A second one about the same property, and changing it
    save(work.get(new), new, nr='ZO 4')
    fourth = last(task)
    check('a second objection about a property is kept, with a warning', about(fourth) == P[1] and 'another objection about this property: ZO 1' in work.text, work.text[-400:])
    work.get(page(fourth)).submit(page(fourth), 'objection', 'save', description='Same')
    check('the warning comes only once', 'There is another objection' not in work.text)
    work.get(page(fourth)).submit(page(fourth), 'objection', 'findProperty', propertySearch=f'{CODE} 7')
    check('a holder of a property not saved yet cannot be added', 'Add as objector' not in work.text)
    work.submit(page(fourth), 'objection', 'save')
    check('the property can be changed', about(fourth) == P[7], work.text[-300:])

    # As SOLA may have recorded them
    sql(f"INSERT INTO application.objection_property (objection_id, ba_unit_id, change_user) VALUES ('{fourth}', '{P[1]}', 'zo')")
    work.get(page(fourth))
    check('one about several properties asks which', f'about several properties: {CODE} 1, {CODE} 7' in work.text and Inputs(work.raw).values['objection:property_input'] == '', work.text[-400:])
    work.submit(page(fourth), 'objection', 'save')
    check('nothing is dropped before one is chosen', about(fourth).count(',') == 1 and 'Choose the property' in work.text)
    work.get(page(fourth)).submit(page(fourth), 'objection', 'save', property_input=P[1])
    check('then it has just that one', about(fourth) == P[1], work.text[-300:])
    sql(f"UPDATE application.objection_property SET ba_unit_id = '{P[4]}' WHERE objection_id = '{fourth}'")
    work.get(page(fourth))
    check('a protected property of an objection is not shown', f'{CODE} 4' not in work.text and P[4] not in work.raw)
    work.submit(page(fourth), 'objection', 'save', description='Edited')
    work.get(page(fourth)).submit(page(fourth), 'objection', 'save', property_input=P[1])
    check('nor replaced by someone who cannot see it', about(fourth) == P[4], about(fourth))

    # Who may look
    view.get(page(first))
    check('someone who may only view jobs sees the property, but not its owners or other properties', view.status == 200 and f'{CODE} 1' in view.text and '1/3' not in view.text and 'Other properties' not in view.text and 'findProperty' not in view.raw)

    # A job with several properties, and with none
    _, task2 = make_job(1, 2)
    new2 = f'/objection.xhtml?task={task2}'
    check('with several on the job none is chosen', Inputs(work.get(new2).raw).values['objection:property_input'] == '' and P[1] in work.raw and P[2] in work.raw and 'Owner or right holder' not in work.text)
    work.get(f'{new2}&property={P[7]}')
    check('one named in the address only is not taken', Inputs(work.raw).values['objection:property_input'] == '' and P[7] not in work.raw)
    work.get(f'{new2}&property={P[2]}&from={first}')
    check('nor an objector of another job', 'started from' not in work.text and WHO['bob'] not in work.raw)

    # People to notify
    nlist = f'/notify-list.xhtml?task={notify}'
    work.get(nlist).submit(nlist, 'notify', 'find')
    who = one('id', 'notify', f"service_id = '{notify}' AND party_id = '{WHO['ann']}'")
    work.get(f'/notify.xhtml?task={notify}&id={who}')
    others = part(work, 'Other properties of this person', 'Service of notice')
    check('a person to notify has the same list', who and f'{CODE} 2' in others and f'{CODE} 3' in others and 'Same name' in others and f'{CODE} 4' not in others and f'{CODE} 1' not in others and 'Record an objection' not in others, others)
    check('not for someone who may only look', 'Other properties' not in view.get(f'/notify.xhtml?task={notify}&id={who}').text and view.status == 200)
finally:
    sql(f"""CREATE TEMP TABLE j AS SELECT id, contact_person_id p FROM application.application WHERE description = '{MARK}';
        CREATE TEMP TABLE who AS SELECT p id FROM j WHERE p IS NOT NULL UNION SELECT id FROM party.party WHERE id LIKE '{CODE}%';
        CREATE TEMP TABLE a AS SELECT address_id id FROM party.party WHERE id IN (SELECT id FROM who) AND address_id IS NOT NULL;
        DELETE FROM application.application_property WHERE application_id IN (SELECT id FROM j); DELETE FROM application.service WHERE application_id IN (SELECT id FROM j); DELETE FROM application.application WHERE id IN (SELECT id FROM j);
        DELETE FROM administrative.party_for_rrr WHERE rrr_id LIKE '{CODE}%'; DELETE FROM administrative.rrr_share WHERE rrr_id LIKE '{CODE}%';
        DELETE FROM administrative.rrr WHERE id LIKE '{CODE}%'; DELETE FROM administrative.ba_unit WHERE id LIKE '{CODE}%';
        DELETE FROM party.party WHERE id IN (SELECT id FROM who); DELETE FROM address.address WHERE id IN (SELECT id FROM a)""")
    clean()
finish()

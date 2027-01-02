#!/usr/bin/env python3
"""Tests creating and changing a job, and the login limit, against a running trial with DEMO data. Checks Registry's or State Land's behaviour, whichever the
setting "product-code" asks for. Everything it creates is removed. After changing that setting by SQL, restart the web service: settings are kept in memory.
Usage: create_job.py <base url> <command that runs psql on the trial database>"""
from concurrent.futures import ThreadPoolExecutor
from trial import *

STATE_LAND = sql("SELECT vl FROM system.setting WHERE name = 'product-code'") == 'ssl'
print('Running as', 'State Land' if STATE_LAND else 'Registry')
MARK = 'zj test ' + secrets.token_hex(4)
make_users({'zj_all': ('true', None), 'zj_edit': ('true', ['ApplnView', 'ApplnEdit']), 'zj_create': ('true', ['ApplnView', 'ApplnCreate']),
            'zj_view': ('true', ['ApplnView']), 'zj_limit': ('true', ['ApplnView'])})
task, task2 = sql("SELECT code FROM application.request_type WHERE status = 'c' ORDER BY code LIMIT 2").split()
agent, agent_name = sql("SELECT p.id, p.name FROM party.party p JOIN party.party_role r ON r.party_id = p.id WHERE r.type_code = 'lodgingAgent' ORDER BY p.id LIMIT 1").split('|')
fees = sql(f"SELECT base_fee, area_base_fee, value_base_fee FROM application.request_type WHERE code = '{task}'").split('|')
sql(f"UPDATE application.request_type SET base_fee = 50, area_base_fee = 0.01, value_base_fee = 0.01 WHERE code = '{task}'")
CONTACT = dict(name='Zed', lastName='Tester', phone='+677 12345', email='zed@example.org', address='1 Test Street') | ({} if STATE_LAND else {'gender_input': 'female'})


def jobs():
    return sql(f"SELECT count(*) FROM application.application WHERE description LIKE '{MARK}%'")


def job(columns):
    return sql(f"SELECT {columns} FROM application.application a LEFT JOIN party.party p ON p.id = a.contact_person_id LEFT JOIN address.address d ON d.id = p.address_id WHERE a.id = '{id_}'")


def new(user, **fields):
    user.get('/job-edit.xhtml')
    return user.submit('/job-edit.xhtml', 'job', 'save', description=MARK, **fields)


def change(user, button='save', **fields):
    return user.submit(f'/job-edit.xhtml?id={id_}', 'job', button, **fields)


try:
    all_ = Browser().login('zj_all')
    check('the jobs page offers "New job"', 'id="new"' in all_.text)
    view = Browser().login('zj_view')
    check('not to a user who may not create jobs', view.inside and 'id="new"' not in view.text)
    check('who cannot open the page by its address either', view.get('/job-edit.xhtml').status == 403, view.status)

    new(all_, **CONTACT)
    check('a job without a task is refused', 'Number of services should be greater than 0' in all_.text and jobs() == '0')
    new(all_, task_input=task, **CONTACT | {'email': 'not an address'})
    check('a wrong email address is refused', 'Invalid email format' in all_.text and jobs() == '0')
    new(all_, task_input=task, **CONTACT | {'phone': 'ring me'})
    check('a wrong phone number is refused', 'Invalid telephone number' in all_.text and jobs() == '0')
    new(all_, task_input=task, firstPart='Lot 1', **CONTACT)
    check('half a property name is refused', 'Fill in both parts' in all_.text and jobs() == '0')
    new(all_, task_input=task, firstPart='Lot 1', lastPart='DP 1', area='many', **CONTACT)
    check('an area that is not a number is refused', 'Area must be a number' in all_.text and jobs() == '0')

    if STATE_LAND:
        new(all_, task_input=task)
        check('State Land: a contact is not required', all_.url.split('?')[0].endswith('/job.xhtml') and jobs() == '1', all_.url)
    else:
        for field, message in {'name': 'contact person name', 'lastName': 'contact person last name', 'address': 'contact person address', 'gender_input': 'Gender must be'}.items():
            new(all_, task_input=task, **CONTACT | {field: ''})
            check(f'Registry: the contact needs {field.split("_")[0]}', message in all_.text and jobs() == '0')

    # Add a task and a property with their buttons, then leave a second task chosen but not added
    all_.get('/job-edit.xhtml').submit('/job-edit.xhtml', 'job', 'addTask', task_input=task)
    all_.submit('/job-edit.xhtml', 'job', 'addProperty', firstPart='Lot 7', lastPart='DP 99', area='1000', value='20000')
    check('added tasks and properties are listed before saving', 'Lot 7 DP 99' in all_.text and '1000' in all_.text)
    all_.submit('/job-edit.xhtml', 'job', 'save', description=MARK + ' <b>main</b>', agent_input=agent, task_input=task2, **CONTACT)
    check('a complete job is saved and shown', all_.url.split('?')[0].endswith('/job.xhtml') and 'Zed Tester' in all_.text and agent_name in all_.text, all_.url)
    id_ = all_.url.split('id=')[1]
    check('text typed in is shown as text, not run as page code', '&lt;b&gt;main' in all_.raw and '<b>main' not in all_.raw)
    check('it has a number and is lodged', job("a.nr <> '' AND a.status_code = 'lodged' AND a.change_user = 'zj_all'") == 't')
    check('both tasks are saved, in order', sql(f"SELECT string_agg(request_type_code, ',' ORDER BY service_order) FROM application.service WHERE application_id = '{id_}'") == f'{task},{task2}')
    check('the contact and address are saved', job('p.name, p.last_name, p.phone, p.email, d.description, p.type_code') == 'Zed|Tester|+677 12345|zed@example.org|1 Test Street|naturalPerson')
    check('the due date follows the task type', job(f"a.expected_completion_date = current_date + (SELECT max(nr_days_to_complete) FROM application.request_type WHERE code IN ('{task}', '{task2}'))") == 't')
    if STATE_LAND:
        check('State Land: assigned to the user who created it', job('a.assignee_id, a.assigned_datetime IS NOT NULL') == 'zj_all|t')
        check('State Land: no fees', job('a.services_fee, a.tax, a.total_fee') == '0.00|0.00|0.00' and 'id="total"' not in all_.text, job('a.services_fee, a.tax, a.total_fee'))
    else:
        check('Registry: not assigned', job('a.assignee_id IS NULL AND a.assigned_datetime IS NULL') == 't')
        # 50 + 1000 x 0.01 + 20000 x 0.01 = 260, plus the second task's base fee, plus tax at SOLA's default 7.5%
        second = float(sql(f"SELECT base_fee FROM application.request_type WHERE code = '{task2}'"))
        want = 260 + second
        got = [float(x) for x in job('a.services_fee, a.tax, a.total_fee').split('|')]
        check('Registry: fees from base, area and value, plus tax', got == [want, round(want * .075, 2), round(want * 1.075, 2)], got)
        check('Registry: the total is shown', f'{got[2]:.2f}' in all_.text)

    # Changing it
    create = Browser().login('zj_create')
    check('may create but not change: no link, and refused by address', 'id="edit"' not in create.get(f'/job.xhtml?id={id_}').text and create.get(f'/job-edit.xhtml?id={id_}').status == 403)
    edit = Browser().login('zj_edit')
    check('a user who may change jobs gets the link', 'id="edit"' in edit.get(f'/job.xhtml?id={id_}').text)
    all_.get(f'/job-edit.xhtml?id={id_}')
    edit.get(f'/job-edit.xhtml?id={id_}')
    check('the page opens with what was saved', 'value="Zed"' in edit.text and 'Lot 7 DP 99' in edit.text)
    remove = re.search(r'id="job:(propertyList:0:\w+)"', edit.text).group(1)
    change(edit, remove)
    check('a property can be removed on the page', 'Lot 7 DP 99' not in edit.text)
    change(edit, description=MARK + ' changed', phone='777', task_input=task)
    check('changes are saved', job('a.description, p.phone') == f'{MARK} changed|777', edit.url)
    check('the removed property is gone and the added task is there', sql(f"SELECT (SELECT count(*) FROM application.application_property WHERE application_id = '{id_}'), (SELECT count(*) FROM application.service WHERE application_id = '{id_}')") == '0|3')
    check('no second contact was made', sql("SELECT count(*) FROM party.party WHERE last_name = 'Tester' AND name = 'Zed' AND change_user LIKE 'zj%'") == '1')
    if not STATE_LAND:
        check('Registry: fees are worked out again, without the removed property', float(job('a.services_fee')) == 100 + second, job('a.services_fee'))
    change(all_, description=MARK + ' overwritten')
    check('someone with an older copy open cannot overwrite it', 'Someone else has changed this' in all_.text and job('a.description') == MARK + ' changed')

    # Protected contact
    sql(f"UPDATE party.party SET redact_code = '02SEC_Restricted' WHERE id = (SELECT contact_person_id FROM application.application WHERE id = '{id_}')")
    edit.get(f'/job-edit.xhtml?id={id_}')
    check('a protected contact is not on the page', edit.status == 200 and 'Tester' not in edit.text and 'protected contact' in edit.text)
    change(edit, description=MARK + ' protected', name='Forged', lastName='Forged', phone='000')
    check('the job can still be changed, but not the protected contact, even with forged fields', job('a.description, p.name, p.last_name, p.phone, d.description') == f'{MARK} protected|Zed|Tester|777|1 Test Street', job('a.description, p.name, p.phone'))
    sql(f"UPDATE party.party SET redact_code = NULL, classification_code = '04SEC_Secret' WHERE id = (SELECT contact_person_id FROM application.application WHERE id = '{id_}')")
    edit.get(f'/job-edit.xhtml?id={id_}')
    change(edit, description=MARK + ' secret', name='Forged')
    check('the same for a secret contact, who stays on the job', job('a.description, p.name') == f'{MARK} secret|Zed', job('a.description, p.name'))
    sql(f"UPDATE party.party SET classification_code = NULL WHERE id = (SELECT contact_person_id FROM application.application WHERE id = '{id_}')")

    # A contact who holds a right in land: only someone with the role for it may change them
    sql(f"""INSERT INTO administrative.rrr (id, ba_unit_id, nr, type_code, status_code, transaction_id, change_user) SELECT 'zj' || left('{id_}', 30), ba_unit_id, 'zj test', type_code, 'current', transaction_id, 'zj' FROM administrative.rrr WHERE status_code = 'current' LIMIT 1;
        INSERT INTO administrative.party_for_rrr (rrr_id, party_id, change_user) SELECT 'zj' || left('{id_}', 30), contact_person_id, 'zj' FROM application.application WHERE id = '{id_}'""")
    edit.get(f'/job-edit.xhtml?id={id_}')
    change(edit, description=MARK + ' holder')
    check('a job whose contact is a right holder can be changed', job('a.description') == MARK + ' holder', edit.text[-300:])
    for what, field in (('phone', 'phone'), ('address', 'address')):
        edit.get(f'/job-edit.xhtml?id={id_}')
        change(edit, **{field: '999'})
        check(f'but not their {what}, without the role', job('p.phone, d.description') == '777|1 Test Street', job('p.phone, d.description'))
    all_.get(f'/job-edit.xhtml?id={id_}')
    change(all_, phone='888')
    check('with the role it can', job('p.phone') == '888', all_.text[-300:])
    change(all_.get(f'/job-edit.xhtml?id={id_}'), description=MARK + ' secret')

    # Only lodged jobs. The version is left as it was, so that the server's own check has to catch it
    edit.get(f'/job-edit.xhtml?id={id_}')
    sql(f"ALTER TABLE application.application DISABLE TRIGGER USER; UPDATE application.application SET status_code = 'completed' WHERE id = '{id_}'; ALTER TABLE application.application ENABLE TRIGGER USER")
    change(edit, description=MARK + ' late')
    check('a completed job cannot be changed', 'Only a lodged job can be changed' in edit.text and job('a.description') == MARK + ' secret')
    check('nor its page opened', edit.get(f'/job-edit.xhtml?id={id_}').status == 403 and 'id="edit"' not in edit.get(f'/job.xhtml?id={id_}').text)

    # Login limit
    with ThreadPoolExecutor(8) as pool:
        refused = list(pool.map(lambda n: Browser().login('zj_limit', 'wrong').refused, range(8)))
    check('8 wrong passwords at once: all refused, 5 counted', all(refused) and sql("SELECT count(*) FROM system.login_attempt WHERE username = 'zj_limit'") == '5')
    check('then even the right password has to wait', Browser().login('zj_limit').refused)
    check('other users are not affected', Browser().login('zj_view').inside)
    sql("UPDATE system.login_attempt SET attempted_at = attempted_at - interval '16 minutes' WHERE username = 'zj_limit'")
    check('after 15 minutes it works again', Browser().login('zj_limit').inside)
    check('and the count starts afresh', sql("SELECT count(*) FROM system.login_attempt WHERE username = 'zj_limit'") == '0')
finally:
    sql(f"""DELETE FROM administrative.party_for_rrr WHERE change_user LIKE 'zj%'; DELETE FROM administrative.rrr WHERE change_user LIKE 'zj%'; UPDATE application.request_type SET base_fee = {fees[0]}, area_base_fee = {fees[1] or 'NULL'}, value_base_fee = {fees[2] or 'NULL'} WHERE code = '{task}';
        CREATE TEMP TABLE j AS SELECT id, contact_person_id p FROM application.application WHERE description LIKE '{MARK}%';
        CREATE TEMP TABLE a AS SELECT address_id id FROM party.party WHERE id IN (SELECT p FROM j) AND address_id IS NOT NULL;
        DELETE FROM application.service WHERE application_id IN (SELECT id FROM j); DELETE FROM application.application_property WHERE application_id IN (SELECT id FROM j);
        DELETE FROM application.application WHERE id IN (SELECT id FROM j); DELETE FROM party.party WHERE id IN (SELECT p FROM j);
        DELETE FROM address.address WHERE id IN (SELECT id FROM a)""")
    clean()
finish()

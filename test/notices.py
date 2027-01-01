#!/usr/bin/env python3
"""Tests serving notices: attempts for one person and for several, the objection period, late objections and the code lists.
Runs against a running trial with DEMO data. Everything it creates is removed. Usage: notices.py <base url> <command that runs psql on the trial database>"""
from datetime import datetime, timedelta, timezone
from trial import *

MARK = 'zn test ' + secrets.token_hex(4)
CODE = 'zn' + secrets.token_hex(4)
WORK = ['ApplnView', 'ApplnEdit', 'StartService', 'CompleteService', 'RevertService', 'slNotify', 'slObjection', 'PartySave', 'PartySearch']
make_users({'zn_all': ('true', None), 'zn_work': ('true', WORK), 'zn_mate': ('true', WORK), 'zn_view': ('true', ['ApplnView'])})


def one(columns, table, where):
    return sql(f'SELECT {columns} FROM application.{table} WHERE {where}')


def row(user, text):
    return next((r for r in re.findall(r'<tr[^>]*>.*?</tr>', user.raw, re.S) if text in unescape(r)), '')


def press(user, form, text, label, path, **fields):
    button = re.search(r'<button[^>]*name="%s:([^"]+)"[^>]*>(?:(?!</button>).)*?>%s<' % (form, label), row(user, text), re.S)
    return button and user.submit(path, form, button.group(1), **fields)


def attempt(user, page, **fields):
    return user.get(page).submit(page, 'service', 'save', **fields)


try:
    all_ = Browser().login('zn_all')
    for code in ('slNotify', 'slObjection'):
        (all_.get('/job-edit.xhtml') if code == 'slNotify' else all_).submit('/job-edit.xhtml', 'job', 'addTask', task_input=code)
    all_.submit('/job-edit.xhtml', 'job', 'save', description=MARK, name='Zed', lastName='Notices', address='1 Test Street', gender_input='female')
    job = all_.url.split('id=')[-1]
    notify, objections = [one('id', 'service', f"application_id = '{job}' AND request_type_code = '{c}'") for c in ('slNotify', 'slObjection')]
    # An objection needs a property; the job's only one is chosen by itself
    sql(f"INSERT INTO application.application_property (id, application_id, name_firstpart, name_lastpart, ba_unit_id, change_user) SELECT '{CODE}prop', '{job}', name_firstpart, name_lastpart, id, 'zn' FROM administrative.ba_unit WHERE status_code = 'current' AND classification_code IS NULL ORDER BY id LIMIT 1")
    path = f'/job.xhtml?id={job}'
    if one('assignee_id', 'application', f"id = '{job}'") == '':
        all_.get(path).submit(path, 'tasks', 'assign')
    list_, olist = f'/notify-list.xhtml?task={notify}', f'/objection-list.xhtml?task={objections}'
    work, mate, view = [Browser().login(u) for u in ('zn_work', 'zn_mate', 'zn_view')]
    early = Browser().login('zn_work').get(list_)
    check('before the task is started nothing can be recorded', early.status == 200 and 'period:save' not in early.raw and 'notify:record' not in early.raw, early.status)
    for name in ('Notifications', 'Objections'):
        press(work.get(path), 'tasks', 'Manage ' + name, 'Start', path)
    doc = 'zn-' + secrets.token_hex(8)
    sql(f"""INSERT INTO source.source (id, la_nr, type_code, recordation, reference_nr, change_user) VALUES ('{doc}', '{doc}', 'notice', now(), '{MARK}', 'zn');
        INSERT INTO application.application_uses_source (application_id, source_id, change_user) VALUES ('{job}', '{doc}', 'zn');
        INSERT INTO party.party (id, type_code, name, last_name, email, change_user) SELECT '{CODE}p' || i, CASE i WHEN 3 THEN 'nonNaturalPerson' ELSE 'naturalPerson' END, '{MARK}', 'P' || i,
            CASE WHEN i < 3 THEN 'p' || i || '@example.org' END, 'zn' FROM generate_series(1, 4) i;
        INSERT INTO application.notify (id, service_id, party_id, change_user) SELECT id, '{notify}', id, 'zn' FROM party.party WHERE name = '{MARK}'""")
    people = [f'{CODE}p{i}' for i in range(1, 5)]
    pages = [f'/notify.xhtml?task={notify}&id={p}' for p in people]
    today = datetime.now(timezone(timedelta(hours=11)))  # the trial runs on Honiara time
    day = lambda n: (today + timedelta(days=n)).strftime('%d/%m/%Y')
    iso = lambda n: (today + timedelta(days=n)).strftime('%Y-%m-%d')

    # One person
    p1 = pages[0]
    blank = Inputs(work.get(p1).raw).values
    check('the date offered is today in the trial\'s time zone', blank['service:date_input'] == day(0), blank['service:date_input'])
    check('all the means are offered, on paper and digital', all(f'value="{c}"' in work.raw for c in ('hand', 'registeredPost', 'fixedToProperty', 'email', 'sms', 'messagingApp')))
    attempt(work, p1)
    check('the means is needed', 'Choose the means of service' in work.text and one('count(*)', 'notify_attempt', f"notify_id = '{people[0]}'") == '0')
    attempt(work, p1, means_input='post', date_input='')
    check('the date is needed', 'Fill in the date the notice' in work.text)
    attempt(work, p1, means_input='post', date_input=day(1))
    check('it cannot be in the future', 'cannot be in the future' in work.text and one('count(*)', 'notify_attempt', f"notify_id = '{people[0]}'") == '0')
    attempt(work, p1, means_input='post', date_input=day(-9), address='PO Box <b>1</b>', result_input='returned')
    first = one('id', 'notify_attempt', f"notify_id = '{people[0]}'")
    check('an attempt is recorded', first and 'Returned' in row(work, 'PO Box') and '<b>1</b>' not in work.raw, work.text[-400:])
    attempt(work, p1, means_input='hand', date_input=day(-2), servedBy='J. Server', result_input='served', proof_input='signedReceipt', document_input=doc, notes='At the shop')
    check('a second one is added, the first is kept', one("string_agg(method_code || result_code, ',' ORDER BY served_date)", 'notify_attempt', f"notify_id = '{people[0]}'") == 'postreturned,handserved')
    check('with its proof and document', 'Signed receipt' in row(work, 'J. Server') and doc in row(work, 'J. Server') and one('source_id', 'notify_attempt', f"notify_id = '{people[0]}' AND method_code = 'hand'") == doc)
    attempt(work, p1, means_input='post', document_input='not-offered')
    check('a document that is not on the job is refused', one("count(*)", 'notify_attempt', "source_id = 'not-offered'") == '0')
    sql(f"DELETE FROM application.notify_attempt WHERE notify_id = '{people[0]}' AND served_date::date = '{iso(0)}'")
    old = press(mate.get(p1), 'service', 'PO Box', 'Change', p1)
    press(work.get(p1), 'service', 'PO Box', 'Change', p1)
    shown = Inputs(work.raw).values
    check('Change fills the form with that entry', (shown['service:date_input'], shown['service:result_input'], shown['service:means_input']) == (day(-9), 'returned', 'post'), shown)
    press(work, 'service', 'J. Server', 'Change', p1)
    shown = Inputs(work.raw).values
    check('and Change on another entry replaces it', (shown['service:date_input'], shown['service:servedBy'], shown['service:address']) == (day(-2), 'J. Server', ''), shown)
    press(work, 'service', 'PO Box', 'Change', p1)
    work.submit(p1, 'service', 'save', notes='Came back')
    check('an entry can be corrected', one('notes || method_code || address_used', 'notify_attempt', f"id = '{first}'") == 'Came backpostPO Box <b>1</b>', work.text[-300:])
    old.submit(p1, 'service', 'save', notes='Older page')
    check('someone with an older page open is told', 'Someone else has changed this' in old.text and one('notes', 'notify_attempt', f"id = '{first}'") == 'Came back')
    check('the earlier version is in the history', one('count(*)', 'notify_attempt_historic', f"id = '{first}' AND notes IS NULL") == '1')

    # Several people
    ticks = lambda *who: {re.search(r'name="notify:([^"]+:tick)"', row(work, f'P{i}')).group(1): 'on' for i in who}
    work.get(list_)
    check('the list shows the latest attempt', 'Served: By hand' in row(work, 'P1') and '2 attempts' in row(work, 'P1') and 'Not yet' in row(work, 'P2') and 'Served so far: 1' in work.text)
    work.submit(list_, 'notify', 'record', means_input='email')
    check('somebody has to be ticked', 'Tick at least one person' in work.text)
    work.get(list_)
    check('no address is chosen beforehand', Inputs(work.raw).values.get('notify:contact_input', '') == '', Inputs(work.raw).values)
    work.submit(list_, 'notify', 'record', means_input='email', date_input=day(-3), **ticks(2, 3))
    shown = Inputs(work.raw).values
    check('which address was used has to be chosen', 'Choose which address or number was used' in work.text and one('count(*)', 'notify_attempt', f"method_code = 'email' AND notify_id LIKE '{CODE}%'") == '0', work.text[-300:])
    check('what was filled in and ticked is kept', (shown['notify:date_input'], shown['notify:means_input']) == (day(-3), 'email') and all('checked' in row(work, f'P{i}') for i in (2, 3)) and 'checked' not in row(work, 'P1'), shown)
    work.submit(list_, 'notify', 'record', contact_input='EMAIL', **ticks(2, 3))
    check('service on several people is recorded at once', one("string_agg(notify_id || coalesce(address_used, '-'), ',' ORDER BY notify_id)", 'notify_attempt', f"method_code = 'email' AND notify_id LIKE '{CODE}%'")
          == f'{people[1]}p2@example.org,{people[2]}-', work.text[-400:])
    check('and it tells whose address is missing', 'Service recorded for 2 people' in work.text and 'For 1 of them the email is not in their record' in work.text)
    check('with the date filled in', one("string_agg(DISTINCT served_date::date::text, ',')", 'notify_attempt', f"method_code = 'email' AND notify_id LIKE '{CODE}%'") == iso(-3))
    check('the others are left alone', one('count(*)', 'notify_attempt', f"notify_id = '{people[3]}'") == '0')
    work.get(list_)
    work.submit(list_, 'notify', 'record', means_input='fax', contact_input='NONE', **ticks(2))
    check('"Do not record" leaves it empty, without a warning', one("coalesce(address_used, '-')", 'notify_attempt', f"method_code = 'fax' AND notify_id = '{people[1]}'") == '-' and 'not in their record' not in work.text)
    sql(f"DELETE FROM application.notify_attempt WHERE method_code = 'fax' AND notify_id = '{people[1]}'; DELETE FROM application.notify_attempt_historic WHERE method_code = 'fax' AND notify_id = '{people[1]}'")
    press(work.get(list_), 'notify', 'P2', 'Remove', list_)
    check('a person with service recorded cannot be taken off the list', 'delete those entries first' in work.text and one('count(*)', 'notify', f"id = '{people[1]}'") == '1')
    press(work.get(pages[1]), 'service', 'p2@example.org', 'Delete', pages[1])
    check('an entry can be deleted, and stays in the history', one('count(*)', 'notify_attempt', f"notify_id = '{people[1]}'") + one('count(*)', 'notify_attempt_historic', f"notify_id = '{people[1]}' AND change_action = 'd'") == '01')

    # Who may see and do what
    check('a viewer can read it but not add or change', 'J. Server' in view.get(p1).text and 'service:save' not in view.raw and not re.search('>(Change|Delete)<', view.raw))
    sql(f"UPDATE party.party SET redact_code = '04SEC_Secret' WHERE id = '{people[0]}'")
    check('for a protected person the address, server and notes are hidden', not any(t in work.get(p1).text for t in ('PO Box', 'J. Server', 'At the shop')) and 'By hand' in work.text and '>Change<' not in work.raw)
    check('someone cleared for it sees them', 'J. Server' in all_.get(p1).text)
    sql(f"UPDATE party.party SET redact_code = NULL WHERE id = '{people[0]}'")

    # Objection period
    period = lambda user, page, **f: user.get(page).submit(page, 'period', 'save', **(dict(start_input='', length='', closing_input='') | f))
    stored = lambda: one("coalesce(start_date::date::text, '-') || ' ' || coalesce(period_length::text, '-') || ' ' || closing_date::date", 'objection_period', f"application_id = '{job}'")
    period(work, list_, length='30')
    check('a length needs a start date', 'Fill in a start date and a length' in work.text and stored() == '')
    period(work, list_, start_input='01/12/2026', length='0')
    check('a length of 0 is refused', 'between 1 and 3650' in work.text and stored() == '')
    period(work, list_, start_input='01/12/2026', closing_input='30/11/2026')
    check('it cannot close before it starts', 'cannot be before the start date' in work.text and stored() == '')
    period(work, list_, start_input='01/12/2026', length='30')
    check('the closing date is worked out', stored() == '2026-12-01 30 2026-12-31' and 'up to and including 31 Dec 2026' in work.text, stored())
    period(work, list_, start_input='30/11/2026', length='3', unit_input='month')
    check('also with a length in months', stored() == '2026-11-30 3 2027-02-28', stored())
    period(work, list_, start_input='01/12/2026', process_input='valuationRevision', unit_input='day', length='30')
    check('the process is kept', one('type_code', 'objection_period', f"application_id = '{job}'") == 'valuationRevision' and stored() == '2026-12-01 30 2026-12-31', stored())
    late_page = Browser().login('zn_mate').get(olist)
    check('the objections page shows the same period', Inputs(late_page.raw).values['period:closing_input'] == '31/12/2026')
    period(work, olist, closing_input='15/12/2026', process_input='')
    check('it can be changed there, to a closing date only', stored() == '- - 2026-12-15', stored())
    late_page.submit(olist, 'period', 'save', length='60')
    check('someone with an older page open is told', 'Someone else has changed this' in late_page.text and stored() == '- - 2026-12-15')
    check('a viewer sees it but cannot change it', '15/12/2026' in view.get(olist).raw and 'period:save' not in view.raw)

    # Late objections
    new = f'/objection.xhtml?task={objections}'
    work.get(new).submit(new, 'objection', 'save', nr='ZN 1', lodged_input='15/12/2026')
    check('an objection on the closing date is in time', 'is late' not in work.text and 'objection:lateDecision' not in work.raw)
    work.get(new).submit(new, 'objection', 'save', nr='ZN 2', lodged_input='16/12/2026')
    late = one('id', 'objection', f"service_id = '{objections}' AND nr = 'ZN 2'")
    page = f'{new}&id={late}'
    check('one a day later is saved, with a warning', late and 'This objection is late: objections closed on 15 Dec 2026' in work.text and 'objection:lateDecision' in work.raw, work.text[-300:])
    check('the list tells which is late', 'Late, not decided' in row(work.get(olist), 'ZN 2') and 'In time' in row(work, 'ZN 1'))
    work.get(page).submit(page, 'objection', 'save', lateDecision_input='accepted')
    check('a decision needs a reason', 'Give the reason' in work.text and one('late_decision', 'objection', f"id = '{late}'") == '')
    work.get(page).submit(page, 'objection', 'save', lateDecision_input='accepted', lateReason='Was in hospital')
    check('the decision and reason are kept', one('late_decision || late_reason', 'objection', f"id = '{late}'") == 'acceptedWas in hospital' and 'Late, accepted' in row(work.get(olist), 'ZN 2'))
    period(work, olist)
    check('the period can be removed; then nothing is late', stored() == '' and 'no objection period now' in work.text and 'Late' not in row(work.get(olist), 'ZN 2'))
    work.get(page).submit(page, 'objection', 'save', description='Changed')
    check('and the earlier decision is not lost', one('late_decision || description', 'objection', f"id = '{late}'") == 'acceptedChanged')

    # Code lists
    codes = '/code-lists.xhtml?list=NOTICE_MEANS'
    check('without the role the code lists are refused', work.get(codes).status == 403 and 'codeLists' not in work.get('/jobs.xhtml').raw)
    add = lambda **f: all_.get(codes).submit(codes, 'codes', 'save', **f)
    press(all_.get(codes), 'codes', 'Registered post', 'Change', codes)
    press(all_, 'codes', 'Messaging app', 'Change', codes)
    check('Change on a second entry shows that one', Inputs(all_.raw).values['codes:name'] == 'Messaging app', Inputs(all_.raw).values)
    add(name='Drone', code='not allowed')
    check('a code with a space is refused', 'without spaces' in all_.text)
    add(name='By hand', code=CODE)
    check('a name that exists already is refused', 'already in the list' in all_.text and one('count(*)', 'notify_method', f"code = '{CODE}'") == '0')
    add(name=MARK, code=CODE, description='New means')
    check('a new means can be added', one('display_value || status', 'notify_method', f"code = '{CODE}'") == MARK + 'c', all_.text[-300:])
    check('and is offered at once', f'value="{CODE}"' in work.get(pages[3]).raw)
    attempt(work, pages[3], means_input=CODE)
    sql(f"UPDATE application.notify_method SET display_value = '{MARK}::::Russian' WHERE code = '{CODE}'")
    press(all_.get(codes), 'codes', CODE, 'Change', codes)
    all_.submit(codes, 'codes', 'save', name=MARK + ' b', active_input='false')
    check('changing the name keeps the other languages', one('display_value || status', 'notify_method', f"code = '{CODE}'") == MARK + ' b::::Russianx', all_.text[-300:])
    check('switched off, it is no longer offered', f'value="{CODE}"' not in work.get(pages[1]).raw)
    check('but older records keep it, and can still be corrected', MARK + ' b' in work.get(pages[3]).text and press(work, 'service', MARK + ' b', 'Change', pages[3]) and f'value="{CODE}"' in work.raw)
    all_.get('/code-lists.xhtml?list=NOTICE_PROOF')
    check('the proofs are a list of their own', 'Signed receipt' in all_.text and 'Registered post' not in all_.text)

    plist = '/code-lists.xhtml?list=OBJECTION_PERIOD'
    all_.get(plist).submit(plist, 'codes', 'save', name=MARK, code=CODE, length='6', unit_input='month')
    check('a process can be added with its usual period', one("period_length || length_unit", 'objection_period_type', f"code = '{CODE}'") == '6month' and '6 months' in row(all_.get(plist), CODE), all_.text[-300:])
    period(work, list_, start_input='01/12/2026', process_input=CODE)
    check('a job with that process gets that period', stored() == '2026-12-01 6 2027-06-01', stored())
    press(all_.get(plist), 'codes', CODE, 'Change', plist)
    all_.submit(plist, 'codes', 'save', length='2')
    check('changing the usual period leaves the job as it is', one('period_length', 'objection_period_type', f"code = '{CODE}'") == '2' and stored() == '2026-12-01 6 2027-06-01')
    period(work, list_)

    # Time zone
    check('without the role the settings are refused', work.get('/settings.xhtml').status == 403)
    all_.get('/settings.xhtml')
    zone = Inputs(all_.raw).values['settings:zone_input']
    check('the settings show the time zone', zone == sql("SELECT vl FROM system.setting WHERE name = 'time-zone'") == 'Pacific/Guadalcanal', zone)
    all_.submit('/settings.xhtml', 'settings', 'save', zone_input='Nowhere/Else')
    check('an unknown one is refused', sql("SELECT vl FROM system.setting WHERE name = 'time-zone'") == zone)
    # Other tests may be running, so the same zone is saved again rather than another
    all_.get('/settings.xhtml').submit('/settings.xhtml', 'settings', 'save')
    check('it can be saved', 'The local time is now ' + today.strftime('%-d %b %Y') in all_.text, all_.text[-300:])
    attempt(work, pages[2], means_input='sms')
    gap = sql(f"SELECT abs(extract(epoch FROM (now() AT TIME ZONE '{zone}') - max(change_time)))::int FROM application.notify_attempt WHERE notify_id = '{people[2]}'")
    check('times of changes are in local time', int(gap) < 120, gap)

    press(work.get(path), 'tasks', 'Manage Notifications', 'Complete', path)
    late_user = Browser().login('zn_mate').get(p1)
    check('after completing, service can only be read', 'J. Server' in late_user.text and 'service:save' not in late_user.raw and 'notify:record' not in late_user.get(list_).raw)
finally:
    sql(f"""CREATE TEMP TABLE j AS SELECT id, contact_person_id p FROM application.application WHERE description = '{MARK}';
        CREATE TEMP TABLE who AS SELECT p AS id FROM j WHERE p IS NOT NULL UNION SELECT id FROM party.party WHERE name = '{MARK}';
        CREATE TEMP TABLE a AS SELECT address_id id FROM party.party WHERE id IN (SELECT id FROM who) AND address_id IS NOT NULL;
        DELETE FROM application.application_property WHERE application_id IN (SELECT id FROM j); DELETE FROM application.service WHERE application_id IN (SELECT id FROM j); DELETE FROM source.source WHERE reference_nr = '{MARK}';
        DELETE FROM application.application WHERE id IN (SELECT id FROM j); DELETE FROM application.notify_method WHERE code = '{CODE}'; DELETE FROM application.objection_period_type WHERE code = '{CODE}';
        DELETE FROM party.party WHERE id IN (SELECT id FROM who); DELETE FROM address.address WHERE id IN (SELECT id FROM a)""")
    clean()
finish()

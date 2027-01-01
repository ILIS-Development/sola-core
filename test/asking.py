#!/usr/bin/env python3
"""Tests email templates, protected code list entries, and asking for information about a job or an objection, with the time to reply and lapsing.
Everything it creates is removed. Run with "alone" it also sends emails; that changes a setting other tests use, so not at the same time as those.
Usage: asking.py <base url> <command that runs psql on the trial database> <address of the mail server's page> <its container> <file with its password> [alone]"""
import json
import time
from datetime import date, timedelta
from trial import *

CODE, MAIL = 'zi' + secrets.token_hex(4), sys.argv[3]
MARK = 'zi test ' + CODE
WORK = ['ApplnView', 'ApplnEdit', 'StartService', 'CompleteService', 'RevertService', 'slObjection', 'PartySave', 'PartySearch']
JOBS = ['ApplnView', 'ApplnEdit', 'ApplnRequisition', 'ApplnResubmit']
make_users({'zi_all': ('true', None), 'zi_work': ('true', WORK), 'zi_jobs': ('true', JOBS), 'zi_lapse': ('true', JOBS + ['ApplnLapse']), 'zi_view': ('true', ['ApplnView']),
            'zi_codes': ('true', ['ApplnView', 'ManageRefdata'])})
TODAY = date.fromisoformat(sql('SELECT current_date'))
day = lambda d: d.strftime('%d/%m/%Y')
long = lambda d: f'{d.day} {d.strftime("%B %Y")}'
LATER = TODAY + timedelta(days=20)


def one(columns, table, where):
    return sql(f'SELECT {columns} FROM application.{table} WHERE {where}')


def row(user, text):
    return next((r for r in re.findall(r'<tr[^>]*>.*?</tr>', user.raw, re.S) if text in unescape(r)), '')


def press(user, form, text, label, path):
    b = re.search(r'<button[^>]*name="%s:([^"]+)"[^>]*>(?:(?!</button>).)*?>%s<' % (form, label), row(user, text), re.S)
    return b and user.submit(path, form, b.group(1))


def make_job(n):
    all_.get('/job-edit.xhtml').submit('/job-edit.xhtml', 'job', 'addTask', task_input='slObjection')
    all_.submit('/job-edit.xhtml', 'job', 'save', description=MARK, name='Zed', lastName=f'Contact{n}', address='1 Test Street', gender_input='female', email=f'{CODE}c{n}@example.org')
    job = all_.url.split('id=')[-1]
    if one('assignee_id', 'application', f"id = '{job}'") == '':
        all_.get(f'/job.xhtml?id={job}').submit(f'/job.xhtml?id={job}', 'tasks', 'assign')
    return job


def ask(user, where, **fields):
    path = '/request.xhtml?' + where
    user.get(path)
    return user.submit(path, 'ask', 'save', **({'type_input': 'information', 'means_input': 'phone', 'address': '12345', 'text': 'A copy of the plan', 'replyBy_input': day(LATER)} | fields))


def last(where):
    return one('id', 'info_request', where + ' ORDER BY asked_date DESC LIMIT 1')


def act(user, request, button, **fields):
    path = f'/request.xhtml?id={request}'
    user.get(path)
    return user.submit(path, 'request', button, **fields)


state = lambda request: one('status_code', 'info_request', f"id = '{request}'")
status = lambda job: one("status_code || ' ' || action_code", 'application', f"id = '{job}'")
objection = lambda n: one('status_code', 'objection', f"id = '{CODE}o{n}'")
overdue = lambda request: sql(f"UPDATE application.info_request SET reply_by = current_date - 1 WHERE id = '{request}'")

try:
    all_, work, jobs, lapse, view, codes = [Browser().login('zi_' + u) for u in ('all', 'work', 'jobs', 'lapse', 'view', 'codes')]

    # Templates and protected entries
    tlist, plist = '/code-lists.xhtml?list=EMAIL_TEMPLATE', '/code-lists.xhtml?list=INFO_REQUEST'
    codes.get(tlist)
    good = dict(name=CODE + ' text', code=CODE, use_input='JOB', subject='About #{job}', message='Dear #{name}, by #{replyBy}: #{request}')
    for wrong in ({'use_input': ''}, {'subject': ''}, {'message': ''}):
        codes.submit(tlist, 'codes', 'save', **(good | wrong))
        check(f'template refused: {wrong}', 'Choose where the text is used' in codes.text and one('count(*)', 'email_template', f"code = '{CODE}'") == '0', codes.text[-300:])
    codes.submit(tlist, 'codes', 'save', **(good | {'message': 'Until #{closingDate}'}))
    check('a field that is not filled in there is refused, and named', 'unknown: "closingDate"' in codes.text and one('count(*)', 'email_template', f"code = '{CODE}'") == '0', codes.text[-300:])
    codes.submit(tlist, 'codes', 'save', **good)
    check('a template is added', one("use_code || '|' || subject || '|' || body", 'email_template', f"code = '{CODE}'") == 'JOB|About #{job}|Dear #{name}, by #{replyBy}: #{request}', codes.text[-300:])
    press(codes, 'codes', CODE, 'Change', tlist)
    codes.submit(tlist, 'codes', 'save', subject='Job #{job}')
    check('and changed', one('subject', 'email_template', f"code = '{CODE}'") == 'Job #{job}')
    check('protected entries are shown, without a way to change them', 'Yes' in row(codes.get(plist), 'More information') and '>Change<' not in codes.raw and 'codes:locked' not in codes.raw)
    codes.submit(plist, 'codes', 'save', name=CODE + ' kind', code=CODE, length='7')
    check('an ordinary entry can still be added', one("period_length || length_unit || is_protected", 'info_request_type', f"code = '{CODE}'") == '7dayfalse', codes.text[-300:])
    stale = Browser().login('zi_codes').get(plist)
    press(stale, 'codes', CODE, 'Change', plist)
    press(all_.get(plist), 'codes', CODE, 'Change', plist)
    check('someone with the role can protect it', 'codes:locked' in all_.raw)
    all_.submit(plist, 'codes', 'save', locked_input='true')
    check('which is saved', one('is_protected', 'info_request_type', f"code = '{CODE}'") == 't', all_.text[-300:])
    stale.submit(plist, 'codes', 'save', length='99')
    check('then the server refuses others', 'This entry is protected' in stale.text and one('period_length', 'info_request_type', f"code = '{CODE}'") == '7', stale.text[-300:])
    press(all_.get(plist), 'codes', CODE, 'Change', plist)
    check('a protected one asks first', 'Change it all the same' in all_.text)
    all_.submit(plist, 'codes', 'save', length='9')
    check('the role can change it', one('period_length', 'info_request_type', f"code = '{CODE}'") == '9', all_.text[-300:])
    tried = [subprocess.run(PSQL + ['-qAt'], input=text, capture_output=True, text=True).stderr for text in (
        f"UPDATE application.info_request_type SET period_length = 1 WHERE code = '{CODE}'", "DELETE FROM application.objection_status WHERE code = 'lapsed'", "UPDATE application.notify_method SET status = 'x' WHERE code = 'email'")]
    check('the database refuses it from any other program', all('is protected' in t for t in tried), tried)

    # A job: ask, reply, more time, lapse
    job, job2 = make_job(1), make_job(2)
    nr = one('nr', 'application', f"id = '{job}'")
    path, about = f'/job.xhtml?id={job}', f'job={job}'
    task = one('id', 'service', f"application_id = '{job}'")
    press(all_.get(path), 'tasks', 'Manage Objections', 'Start', path)
    check('asking is offered to those who may', 'id="ask"' in jobs.get(path).raw and 'id="ask"' not in view.get(path).raw and 'id="ask"' not in work.get(path).raw)
    check('and refused to others', view.get('/request.xhtml?' + about).status == 403 and work.get('/request.xhtml?' + about).status == 403)
    for wrong in ({'type_input': ''}, {'means_input': ''}, {'text': ' '}):
        ask(jobs, about, **wrong)
        check(f'needed: {list(wrong)[0]}', 'write what is needed' in jobs.text and status(job) != 'requisitioned requisition', jobs.text[-300:])
    sql(f"INSERT INTO application.info_request_type (code, display_value) VALUES ('{CODE}n', '{CODE} without')")
    ask(jobs, about, type_input=CODE + 'n', replyBy_input='')
    check('the last day is needed if the kind has no usual time', 'last day to reply' in jobs.text.lower() and last(f"application_id = '{job}'") == '', jobs.text[-300:])
    ask(jobs, about, replyBy_input=day(TODAY - timedelta(days=1)))
    check('it cannot be in the past', 'today or later' in jobs.text and last(f"application_id = '{job}'") == '', jobs.text[-300:])
    ask(jobs, about, person_input='someone-else')
    check('only the people of the job can be asked', last(f"application_id = '{job}'") == '')
    twice = Browser().login('zi_jobs').get('/request.xhtml?' + about)
    ask(jobs, about)
    first = last(f"application_id = '{job}'")
    check('the request is recorded, and the job is on hold as in SOLA', state(first) == 'waiting' and status(job) == 'requisitioned requisition' and 'The job is on hold' in jobs.text, status(job) + jobs.text[-300:])
    twice.submit('/request.xhtml?' + about, 'ask', 'save', type_input='information', means_input='phone', text='Again', replyBy_input=day(LATER))
    check('it is not asked twice', one('count(*)', 'info_request', f"application_id = '{job}'") == '1', twice.text[-300:])
    check('its tasks cannot be worked on', 'cannot be changed now' in work.get(f'/objection-list.xhtml?task={task}').text)
    check('the job shows the days left', 'Waiting, 20 days left' in row(jobs.get(path), 'More information'), row(jobs, 'More information'))
    check('so does the list over all jobs', 'Waiting, 20 days left' in row(view.get('/requests.xhtml'), nr))
    check('someone who may only look can open it, not act', view.get(f'/request.xhtml?id={first}').status == 200 and 'request:answer' not in view.raw and 'request:lapse' not in view.raw)
    check('lapsing needs its own role', 'request:lapse' not in jobs.get(f'/request.xhtml?id={first}').raw and 'request:answer' in jobs.raw and 'request:lapse' in lapse.get(f'/request.xhtml?id={first}').raw)
    act(lapse, first, 'lapse')
    check('it cannot lapse before the time is over', f'up to and including {LATER.day} {LATER.strftime("%b %Y")}' in lapse.text and state(first) == 'waiting' and status(job).startswith('requisitioned'), lapse.text[-400:])
    stale = Browser().login('zi_jobs').get(f'/request.xhtml?id={first}')
    act(jobs, first, 'change', replyBy_input=day(LATER + timedelta(days=5)))
    check('more time can be given', one('reply_by::date', 'info_request', f"id = '{first}'") == str(LATER + timedelta(days=5)), jobs.text[-300:])
    check('the history keeps the first date', one('reply_by::date', 'info_request_historic', f"id = '{first}' LIMIT 1") == str(LATER))
    stale.submit(f'/request.xhtml?id={first}', 'request', 'answer', reply='Old page')
    check('an old page cannot overwrite that', 'Someone else has changed this' in stale.text and state(first) == 'waiting', stale.text[-300:])
    act(jobs, first, 'answer', reply=' ')
    check('a reply needs words', 'Write what the reply was' in jobs.text and state(first) == 'waiting')
    act(jobs, first, 'answer', reply='Brought the <b>plan</b>')
    check('with the reply the job goes on', state(first) == 'answered' and status(job) == 'lodged resubmit' and 'The reply is recorded' in jobs.text, status(job) + jobs.text[-300:])
    check('the reply is kept, as plain text', 'Brought the &lt;b&gt;plan' in jobs.get(f'/request.xhtml?id={first}').raw and 'request:answer' not in jobs.raw)
    check('it is no longer in the list', row(view.get('/requests.xhtml'), nr) == '')
    ask(jobs, about, type_input=CODE, replyBy_input='')
    second = last(f"application_id = '{job}'")
    check('the usual time to reply is used', second != first and one('reply_by::date - current_date', 'info_request', f"id = '{second}'") == '9', jobs.text[-300:])
    act(jobs, second, 'cancel')
    check('a request can be cancelled, and the job goes on', state(second) == 'cancelled' and status(job) == 'lodged resubmit')
    ask(lapse, f'job={job2}', type_input='correction', text='Sign the form')
    third = last(f"application_id = '{job2}'")
    overdue(third)
    check('an overdue one is shown', 'Overdue by 1 day' in row(view.get('/requests.xhtml'), one('nr', 'application', f"id = '{job2}'")), view.text[-300:])
    sql(f"UPDATE application.info_request SET email_result = 'notSent' WHERE id = '{third}'")
    act(lapse, third, 'lapse')
    check('it cannot lapse if the email never went out', 'has not been sent' in lapse.text and state(third) == 'waiting', lapse.text[-300:])
    sql(f"UPDATE application.info_request SET email_result = NULL WHERE id = '{third}'")
    act(lapse, third, 'lapse')
    check('after the time the job can lapse, as in SOLA', state(third) == 'lapsed' and status(job2) == 'annulled lapse' and 'The job has lapsed' in lapse.text, status(job2) + lapse.text[-300:])

    # An objection, with two objectors
    sql(f"""INSERT INTO party.party (id, type_code, name, last_name, email, change_user) SELECT '{CODE}p' || i, 'naturalPerson', '{MARK}', 'P' || i, CASE i WHEN 1 THEN '{CODE}p1@example.org' END, 'zi' FROM generate_series(1, 2) i;
        INSERT INTO application.objection (id, service_id, nr, status_code, lodged_date, description, change_user) SELECT '{CODE}o' || i, '{task}', CASE WHEN i < 3 THEN 'ZI ' || i END, CASE i WHEN 3 THEN 'closed' ELSE 'open' END, now(), 'Too high', 'zi' FROM generate_series(1, 3) i;
        INSERT INTO application.objection_property (objection_id, ba_unit_id, change_user) SELECT o, (SELECT min(id) FROM administrative.ba_unit WHERE status_code = 'current' AND classification_code IS NULL), 'zi' FROM unnest(ARRAY['{CODE}o1', '{CODE}o2', '{CODE}o3']) o;
        INSERT INTO application.objection_party (objection_id, party_id, change_user) SELECT o, p, 'zi' FROM unnest(ARRAY['{CODE}o1', '{CODE}o2', '{CODE}o3']) o, unnest(ARRAY['{CODE}p1', '{CODE}p2']) p""")
    o = [f'task={task}&objection={CODE}o{n}' for n in (1, 2, 3)]
    opage = [f'/objection.xhtml?task={task}&id={CODE}o{n}' for n in (1, 2, 3)]
    seen = work.get(opage[0])
    seen = [seen.status, seen.url, status(job), one('assignee_id', 'application', f"id = '{job}'"), one('status_code', 'service', f"id = '{task}'"), seen.text[-1500:]]
    check('asking an objector is offered, unless it is settled', 'infoRequests:ask' in work.get(opage[0]).raw and 'infoRequests:ask' not in work.get(opage[2]).raw and 'infoRequests:ask' not in jobs.get(opage[0]).raw, seen)
    check('"Waiting for information" and "Lapsed" are not offered by hand', 'Lapsed' not in work.get(opage[0]).text and 'Waiting for information' not in work.text)
    work.submit(opage[0], 'objection', 'save', status_input='lapsed')
    check('nor accepted', objection(1) == 'open')
    ask(work, o[0], person_input=CODE + 'p1')
    a = last(f"objection_id = '{CODE}o1'")
    check('only the objection waits, not the job', objection(1) == 'infoRequested' and status(job).startswith('lodged') and 'The objection is waiting' in work.text, objection(1) + work.text[-300:])
    check('the timeline has it', f'Asked {MARK} P1 for information, to reply by {long(LATER)}' in row(work.get(opage[0]), 'Asked ' + MARK))
    ask(work, o[0], person_input=CODE + 'p1')
    check('nobody is asked twice at once', 'was asked already' in work.text and one('count(*)', 'info_request', f"objection_id = '{CODE}o1'") == '1', work.text[-300:])
    ask(work, o[0], person_input=CODE + 'p2')
    b = last(f"objection_id = '{CODE}o1' AND party_id = '{CODE}p2'")
    work.get(opage[0]).submit(opage[0], 'objection', 'save', status_input='resolved')
    check('the status cannot be changed while a reply is awaited', 'cancel the request first' in work.text and objection(1) == 'infoRequested', work.text[-300:])
    work.get(opage[0]).submit(opage[0], 'objection', 'save', description='Much too high')
    check('other details can', one('description', 'objection', f"id = '{CODE}o1'") == 'Much too high')
    overdue(a)
    act(work, a, 'lapse')
    check('it does not lapse while the other objector has time', 'has still to reply' in work.text and objection(1) == 'infoRequested', work.text[-300:])
    act(work, b, 'answer', reply='Sent a report')
    check('one reply is not enough', state(b) == 'answered' and objection(1) == 'infoRequested')
    act(work, a, 'answer', reply='Sent late')
    check('with the last reply the earlier status is back', objection(1) == 'open' and 'Reply from' in row(work.get(opage[0]), 'Sent late'))
    ask(work, o[1], person_input=CODE + 'p1')
    c = last(f"objection_id = '{CODE}o2'")
    overdue(c)
    list_ = f'/objection-list.xhtml?task={task}'
    check('a waiting objection is not settled', '2 of 3 not settled' in work.get(list_).text, work.text[-300:])
    act(work, c, 'lapse')
    check('an objection can lapse', state(c) == 'lapsed' and objection(2) == 'lapsed' and 'did not reply by' in row(work.get(opage[1]), 'Lapsed: '), work.text[-300:])
    check('then it is settled', '1 of 3 not settled' in work.get(list_).text)
    press(work, 'objections', 'ZI 2', 'Delete', list_)
    check('an objection with a request cannot be deleted', 'cannot be deleted' in work.text and objection(2) == 'lapsed', work.text[-300:])
    ask(work, o[2], person_input=CODE + 'p1')
    check('about a settled one nothing can be asked', 'is settled' in work.text and one('count(*)', 'info_request', f"objection_id = '{CODE}o3'") == '0')
    press(work.get(path), 'tasks', 'Manage Objections', 'Complete', path)
    check('completing warns about the one left', 'not settled yet: 1 of 3.' in work.text, work.text[-300:])
    press(work, 'tasks', 'Manage Objections', 'Reopen', path)

    # By email
    setting = lambda: sql("SELECT vl FROM system.setting WHERE name = 'email-enable-email-service'")
    if len(sys.argv) > 6:  # alone, so the setting can be changed
        before = setting()
        sql("UPDATE system.setting SET vl = '1' WHERE name = 'email-enable-email-service'")
        try:
            work.get('/request.xhtml?' + o[0])
            check('the standard text is there already', '#{request}' in Inputs(work.raw).values['ask:message'])
            ask(work, o[0], person_input=CODE + 'p2', means_input='email')
            check('a person without an address cannot be asked by email', 'no valid email address' in work.text and objection(1) == 'open', work.text[-300:])
            sql(f"DELETE FROM application.objection_property WHERE objection_id = '{CODE}o1'")  # as in older records
            ask(work, o[0], person_input=CODE + 'p1', means_input='email', subject='Objection #{objection} #{property}')
            check('a field without a value is refused, and nothing is changed', '"property" has no value' in work.text and objection(1) == 'open' and sql(f"SELECT count(*) FROM system.email WHERE recipient LIKE '{CODE}%'") == '0', work.text[-300:])
            jobs.get('/request.xhtml?' + about)
            jobs.submit('/request.xhtml?' + about, 'ask', 'useTemplate', template_input=CODE, text='Typed')
            kept = Inputs(jobs.raw).values
            check('another standard text can be chosen, and what was typed is kept', kept['ask:subject'] == 'Job #{job}' and kept['ask:text'].strip() == 'Typed', kept)
            ask(work, o[0], person_input=CODE + 'p1', means_input='email', text='The <i>plan</i>')
            d = last(f"objection_id = '{CODE}o1'")
            check('it is sent', any(time.sleep(.5) or one('email_result', 'info_request', f"id = '{d}'") == 'sent' for _ in range(60)), one('email_result, email_error', 'info_request', f"id = '{d}'") + work.text[-300:])
            found = json.load(urllib.request.urlopen(f'{MAIL}/api/v1/search?query=to:{CODE}p1@example.org', timeout=10))['messages']
            text = json.load(urllib.request.urlopen(f"{MAIL}/api/v1/message/{found[0]['ID']}", timeout=10))['HTML'] if found else ''
            check('with the request, the date and the objection filled in', len(found) == 1 and 'ZI 1' in found[0]['Subject'] and 'The &lt;i&gt;plan&lt;/i&gt;' in text and long(LATER) in text and nr in text, text)
            check('the request keeps the email', 'Subject: Your objection (ZI 1)' in work.get(f'/request.xhtml?id={d}').text)
            sql(f"INSERT INTO system.email (id, recipient, subject, body, time_to_send, attempt) VALUES ('{CODE}q', '{CODE}q@example.org', 's', 'b', now() + interval '1 hour', 1); UPDATE application.info_request SET email_id = '{CODE}q', email_result = 'waiting' WHERE id = '{d}'")
            act(work, d, 'cancel')
            check('an email still waiting is taken back with the request', state(d) == 'cancelled' and sql(f"SELECT count(*) FROM system.email WHERE id = '{CODE}q'") == '0' and objection(1) == 'open', work.text[-300:])
        finally:
            sql(f"UPDATE system.setting SET vl = '{before}' WHERE name = 'email-enable-email-service'")

    # Protected people and jobs
    sql(f"UPDATE party.party SET redact_code = '05SEC_TopSecret' WHERE id = '{CODE}p2'")
    work.get(f'/request.xhtml?id={b}')
    check('a protected person is not shown', work.status == 200 and MARK + ' P2' not in work.text and 'Sent a report' not in work.text and 'Restricted' in work.text, work.text[-300:])
    check('and cannot be asked', MARK + ' P2' not in work.get('/request.xhtml?' + o[0]).text)
    ask(jobs, about)
    sql(f"UPDATE application.application SET classification_code = '05SEC_TopSecret' WHERE id = '{job}'")
    check('requests of a protected job are hidden', row(view.get('/requests.xhtml'), nr) == '' and view.get(f'/request.xhtml?id={first}').status == 404 and row(all_.get('/requests.xhtml'), nr) != '')
finally:
    sql(f"""SELECT set_config('sola.change_protected', 'yes', false); DELETE FROM system.email WHERE recipient LIKE '{CODE}%';
        CREATE TEMP TABLE j AS SELECT id, contact_person_id p FROM application.application WHERE description = '{MARK}';
        CREATE TEMP TABLE who AS SELECT p AS id FROM j WHERE p IS NOT NULL UNION SELECT id FROM party.party WHERE name = '{MARK}';
        CREATE TEMP TABLE a AS SELECT address_id id FROM party.party WHERE id IN (SELECT id FROM who) AND address_id IS NOT NULL;
        DELETE FROM application.service WHERE application_id IN (SELECT id FROM j); DELETE FROM application.application WHERE id IN (SELECT id FROM j);
        DELETE FROM party.party WHERE id IN (SELECT id FROM who); DELETE FROM address.address WHERE id IN (SELECT id FROM a);
        DELETE FROM application.info_request_type WHERE code IN ('{CODE}', '{CODE}n'); DELETE FROM application.email_template WHERE code = '{CODE}'""")
    clean()
finish()

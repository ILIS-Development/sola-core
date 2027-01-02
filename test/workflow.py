#!/usr/bin/env python3
"""Tests the notification and objection tasks: starting and completing them, finding people to notify, objections, objectors and the timeline.
Runs against a running trial with DEMO data. Everything it creates is removed. Usage: workflow.py <base url> <command that runs psql on the trial database>"""
from trial import *

STATE_LAND = sql("SELECT vl FROM system.setting WHERE name = 'product-code'") == 'ssl'
MARK = 'zw test ' + secrets.token_hex(4)
WORK = ['ApplnView', 'ApplnEdit', 'StartService', 'CompleteService', 'RevertService', 'slNotify', 'slObjection', 'PartySave', 'PartySearch']
make_users({'zw_all': ('true', None), 'zw_work': ('true', WORK), 'zw_mate': ('true', WORK), 'zw_view': ('true', ['ApplnView']),
            'zw_noparty': ('true', ['ApplnView', 'slNotify', 'slObjection'])})
CONTACT = dict(name='Zed', lastName='Workflow', address='1 Test Street', gender_input='female')


def one(columns, table, where):
    return sql(f'SELECT {columns} FROM application.{table} WHERE {where}')


def task(code, job_=None):
    return one('id', 'service', f"application_id = '{job_ or job}' AND request_type_code = '{code}'")


def status(id_):
    return one('status_code', 'service', f"id = '{id_}'")


def row(user, text):
    return next((r for r in re.findall(r'<tr[^>]*>.*?</tr>', user.raw, re.S) if text in unescape(r)), '')


def press(user, form, text, label, path):
    """Presses the button with this label in the table row holding this text."""
    button = re.search(r'<button[^>]*name="%s:([^"]+)"[^>]*>(?:(?!</button>).)*?>%s<' % (form, label), row(user, text), re.S)
    return button and user.submit(path, form, button.group(1))


def add_person(user, **fields):
    path = f'/notify.xhtml?task={notify}'
    return user.get(path).submit(path, 'person', 'save', **dict(relationship_input='other') | fields)


def save_objection(user, id_='', **fields):
    path = f'/objection.xhtml?task={objections}' + (f'&id={id_}' if id_ else '')
    return user.get(path).submit(path, 'objection', 'save', **fields)


try:
    # Two owners' worth of demo property: one person owning several, listed by name as the job page does
    kind = '=' if STATE_LAND else '<>'
    owner = sql("""SELECT p.party_id FROM administrative.ba_unit b JOIN administrative.rrr r ON r.ba_unit_id = b.id AND r.status_code = 'current'
        JOIN administrative.party_for_rrr p ON p.rrr_id = r.id WHERE b.status_code = 'current' GROUP BY 1 HAVING count(DISTINCT b.id) > 1 ORDER BY count(DISTINCT b.id) DESC, 1 LIMIT 1""")
    owned = [r.split('|') for r in sql(f"""SELECT DISTINCT b.id, b.name_firstpart, b.name_lastpart FROM administrative.ba_unit b JOIN administrative.rrr r ON r.ba_unit_id = b.id
        AND r.status_code = 'current' JOIN administrative.party_for_rrr p ON p.rrr_id = r.id WHERE b.status_code = 'current' AND p.party_id = '{owner}' ORDER BY 1""").split('\n')]
    all_ = Browser().login('zw_all')
    all_.get('/job-edit.xhtml').submit('/job-edit.xhtml', 'job', 'addTask', task_input='slNotify')
    all_.submit('/job-edit.xhtml', 'job', 'addTask', task_input='slObjection')
    for _, first, last in owned:
        all_.submit('/job-edit.xhtml', 'job', 'addProperty', firstPart=first, lastPart=last)
    all_.submit('/job-edit.xhtml', 'job', 'save', description=MARK, **CONTACT)
    job = all_.url.split('id=')[-1]
    notify, objections = task('slNotify'), task('slObjection')
    check('a job with both tasks and its properties is made', notify and objections and one('count(*)', 'application_property', f"application_id = '{job}'") == str(len(owned)), all_.url)

    # Starting
    work, mate, view = [Browser().login(u) for u in ('zw_work', 'zw_mate', 'zw_view')]
    path = f'/job.xhtml?id={job}'
    if not STATE_LAND:
        check('Registry: an unassigned job cannot be worked on', '>Start<' not in all_.get(path).raw and 'tasks:assign' in all_.raw)
        all_.submit(path, 'tasks', 'assign')
    check('the job is assigned', one('assignee_id', 'application', f"id = '{job}'") == 'zw_all')
    check('assigning keeps the rest of the job', one('description', 'application', f"id = '{job}'") == MARK)
    check('a viewer gets no buttons', not re.search('>(Start|Complete|Reopen)<', view.get(path).raw))
    check('nothing can be recorded before the task is started', work.get(f'/notify.xhtml?task={notify}').status == 403)
    work.get(path)
    press(work, 'tasks', 'Manage Notifications', 'Start', path)
    check('starting opens the page of the task', work.url.endswith(f'/notify-list.xhtml?task={notify}') and status(notify) == 'pending', work.url)
    work.get(path)
    press(work, 'tasks', 'Manage Objections', 'Start', path)
    check('the same for objections', work.url.endswith(f'/objection-list.xhtml?task={objections}') and status(objections) == 'pending', work.url)

    # People to notify
    list_ = f'/notify-list.xhtml?task={notify}'
    expected = sql(f"""SELECT count(DISTINCT p.party_id) FROM administrative.rrr r JOIN administrative.party_for_rrr p ON p.rrr_id = r.id
        WHERE r.status_code = 'current' AND r.ba_unit_id IN ({','.join("'" + o[0] + "'" for o in owned)})""")
    work.get(list_).submit(list_, 'notify', 'find')
    check('everyone with rights over the properties is found', one('count(*)', 'notify', f"service_id = '{notify}'") == expected and 'added.' in work.text, work.text[-300:])
    check('an owner of several properties is listed once, with all of them', one('count(*)', 'notify_property p JOIN application.notify n ON n.id = p.notify_id',
          f"n.service_id = '{notify}' AND n.party_id = '{owner}'") == str(len(owned)))
    check('the change is recorded under the user', one("count(*) FILTER (WHERE change_user = 'zw_work')", 'notify', f"service_id = '{notify}'") == expected)
    check('the job shows how many', ('person' if expected == '1' else 'people') + ' to notify' in work.get(path).text)
    work.get(list_).submit(list_, 'notify', 'find')
    check('a second search adds nobody twice', one('count(*)', 'notify', f"service_id = '{notify}'") == expected and 'Nobody new' in work.text)
    first = one('id', 'notify', f"service_id = '{notify}' AND party_id = '{owner}'")
    press(work.get(list_ + '&name='), 'notify', first, 'Remove', list_)
    check('a person can be taken off the list', one('count(*)', 'notify', f"id = '{first}'") == '0', work.url)
    work.get(list_).submit(list_, 'notify', 'find')
    check('and is not brought back by the search', one('count(*)', 'notify', f"service_id = '{notify}' AND party_id = '{owner}'") == '0')

    # State land is held by a State Landholder; other land on the same job has an owner
    holder = lambda type_, right: sql(f"""SELECT b.id, b.name_firstpart, b.name_lastpart, p.party_id FROM administrative.ba_unit b JOIN administrative.rrr r ON r.ba_unit_id = b.id AND r.status_code = 'current' AND r.type_code = '{right}'
        JOIN administrative.party_for_rrr p ON p.rrr_id = r.id WHERE b.status_code = 'current' AND b.type_code = '{type_}' AND b.classification_code IS NULL AND b.redact_code IS NULL ORDER BY b.name_firstpart, b.name_lastpart LIMIT 1""").split('|')
    state, private = holder('stateLand', 'stateOwnership'), holder('basicPropertyUnit', 'ownership')
    for lands, usual in (([state], 'stateLandholder'), ([state, private], 'owner')):
        all_.get('/job-edit.xhtml').submit('/job-edit.xhtml', 'job', 'addTask', task_input='slNotify')
        for _, first, last, _ in lands:
            all_.submit('/job-edit.xhtml', 'job', 'addProperty', firstPart=first, lastPart=last)
        all_.submit('/job-edit.xhtml', 'job', 'save', description=MARK, **CONTACT)
        other = all_.url.split('id=')[-1]
        if one('assignee_id', 'application', f"id = '{other}'") == '':
            all_.get(f'/job.xhtml?id={other}').submit(f'/job.xhtml?id={other}', 'tasks', 'assign')
        second = one('id', 'service', f"application_id = '{other}'")
        sql(f"UPDATE application.service SET status_code = 'pending' WHERE id = '{second}'")
        check(f'with {len(lands)} kind(s) of land, a new person starts as {usual}', Inputs(all_.get(f'/notify.xhtml?task={second}').raw).values['person:relationship_input'] == usual)
        there = f'/notify-list.xhtml?task={second}'
        all_.get(there).submit(there, 'notify', 'find')
        as_ = lambda party: one('relationship_type_code', 'notify', f"service_id = '{second}' AND party_id = '{party}'")
        check('the agency is the State Landholder', as_(state[3]) == 'stateLandholder' and 'State Landholder' in all_.get(there).text, as_(state[3]))
    check('and the owner of other land is its owner', as_(private[3]) == 'owner', as_(private[3]))

    add_person(work, name='', lastName='')
    check('a person is needed', 'Choose a person, or fill in' in work.text)
    add_person(work, name=MARK, email='no address')
    check('a wrong email address is refused', 'Invalid email format' in work.text and sql(f"SELECT count(*) FROM party.party WHERE name = '{MARK}'") == '0')
    doc = 'zw-' + secrets.token_hex(8)
    sql(f"""INSERT INTO source.source (id, la_nr, type_code, recordation, reference_nr, change_user) VALUES ('{doc}', '{doc}', 'notice', now(), '{MARK}', 'zw');
        INSERT INTO application.application_uses_source (application_id, source_id, change_user) VALUES ('{job}', '{doc}', 'zw')""")
    add_person(work, name=MARK, lastName='<b>Neighbour</b>', address='2 Test Street', description='Letter sent', properties=[owned[0][0]], documents=[doc])
    person = one('id', 'notify', f"service_id = '{notify}' AND relationship_type_code = 'other'")
    check('a new person can be added', work.url.endswith(list_) and person and '&lt;b&gt;Neighbour' in work.raw and '2 Test Street' in work.text, work.text[-300:])
    check('with their property and letter', one('count(*)', 'notify_property', f"notify_id = '{person}' AND ba_unit_id = '{owned[0][0]}'") + one('count(*)', 'notify_uses_source', f"notify_id = '{person}' AND source_id = '{doc}'") == '11')
    page = f'/notify.xhtml?task={notify}&id={person}'
    mate.get(page)
    work.get(page).submit(page, 'person', 'save', description='Letter returned', properties=[owned[0][0], owned[1][0]])
    check('it can be changed: another property ticked, the letter unticked', one('description', 'notify', f"id = '{person}'") == 'Letter returned' and one('count(*)', 'notify_property', f"notify_id = '{person}'")
          + one('count(*)', 'notify_uses_source', f"notify_id = '{person}'") == '20')
    mate.submit(page, 'person', 'save', description='Older page')
    check('someone with an older page open is told', 'Someone else has changed this' in mate.text and one('description', 'notify', f"id = '{person}'") == 'Letter returned', mate.status)
    work.get(page).submit(page, 'person', 'save', properties=['not-offered'])
    check('a property that was not offered is refused', one('count(*)', 'notify_property', f"ba_unit_id = 'not-offered'") == '0')
    party = one('party_id', 'notify', f"id = '{person}'")
    path2 = f'/notify.xhtml?task={notify}'
    work.get(path2).submit(path2, 'person', 'findPerson', search=MARK)
    check('someone already in the system can be found', f'value="{party}"' in work.raw)
    work.submit(path2, 'person', 'save', partyId_input=party)
    check('but not listed twice', 'already on the list' in work.text and one('count(*)', 'notify', f"service_id = '{notify}' AND party_id = '{party}'") == '1')
    sql(f"UPDATE party.party SET redact_code = '04SEC_Secret' WHERE id = '{party}'")
    work.get(path2).submit(path2, 'person', 'findPerson', search=MARK)
    check('a protected person cannot be found by name', party not in work.raw and 'Nobody found' in work.text)
    check('and is shown as "Restricted" in the list', 'Restricted' in work.get(list_).text and MARK not in work.text and '2 Test Street' not in work.text)
    check('nor can the list be searched for that name', person not in work.get(f'{list_}&name={urllib.parse.quote(MARK)}').raw and person in all_.get(f'{list_}&name={urllib.parse.quote(MARK)}').raw)
    work.get(page).submit(page, 'person', 'save', description='Changed', properties=[])
    check('saving leaves the protected person alone', sql(f"SELECT name FROM party.party WHERE id = '{party}'") == MARK and one('description', 'notify', f"id = '{person}'") == 'Changed', work.status)
    sql(f"UPDATE party.party SET redact_code = NULL WHERE id = '{party}'")

    sql(f"""INSERT INTO party.party (id, type_code, name, last_name, change_user) SELECT 'zw' || i || '{notify}', 'naturalPerson', '{MARK} page', lpad(i::text, 3, '0'), 'zw' FROM generate_series(1, 60) i;
        INSERT INTO application.notify (id, service_id, party_id, change_user) SELECT id, '{notify}', id, 'zw' FROM party.party WHERE name = '{MARK} page'""".replace("|| i || '" + notify, "|| i || '" + notify[:30]))
    pages = f"{list_}&name={urllib.parse.quote(MARK + ' page')}"
    first50 = set(re.findall(r'page (\d{3})', work.get(pages).text))
    check('a long list comes in pages', len(first50) == 50 and '60 in the list' in work.text and 'notify:next' in work.raw and 'notify:previous' not in work.raw, len(first50))
    rest = set(re.findall(r'page (\d{3})', work.get(pages + '&from=50').text))
    check('and the next page has the rest', len(rest) == 10 and not rest & first50 and 'notify:next' not in work.raw and 'notify:previous' in work.raw, len(rest))

    # Objections
    olist = f'/objection-list.xhtml?task={objections}'
    save_objection(work, lodged_input='')
    check('the lodged date is needed', 'Fill in the date' in work.text and one('count(*)', 'objection', f"service_id = '{objections}'") == '0')
    save_objection(work, lodged_input='10/12/2026', resolved_input='09/12/2026')
    check('it cannot be resolved before it was lodged', 'cannot be before the lodged date' in work.text)
    save_objection(work, nr='OBJ 1', lodged_input='10/12/2026', description='Value <i>too high</i>', property_input=owned[0][0], documents=[doc])
    obj = one('id', 'objection', f"service_id = '{objections}'")
    page = f'/objection.xhtml?task={objections}&id={obj}'
    check('an objection is recorded, with its property and document', work.url.endswith(page.split('?')[1]) and one("status_code || nr || lodged_date::date", 'objection', f"id = '{obj}'") == 'lodgedOBJ 12026-12-10'
          and one('count(*)', 'objection_property', f"objection_id = '{obj}'") + one('count(*)', 'objection_uses_source', f"objection_id = '{obj}'") == '11', work.url)
    check('typed text is shown as text', '<i>too high' not in work.raw)
    blank = Inputs(Browser().login('zw_work').get(f'/objection.xhtml?task={objections}').raw).values
    check('the next one starts empty, with only the status filled in', not any(blank[f'objection:{f}'] for f in ('nr', 'lodged_input', 'description', 'resolved_input', 'resolution')) and blank['objection:status_input'] == 'lodged', blank)
    check('and can be started from the one just saved, or above the list', 'objection:another' in work.raw and (lambda r: 0 < r.find('objections:add') < r.find('objections:list'))(work.get(olist).raw))
    work.get(page)
    check('the job shows "1 Objection", as in SOLA', '1 Objection' in work.get(path).text)
    work.get(page).submit(page, 'objectors', 'add', name=MARK + ' objector', address='3 Test Street')
    who = one('party_id', 'objection_party', f"objection_id = '{obj}'")
    check('an objector is added', who and '3 Test Street' in work.text, work.url)
    work.submit(page, 'objectors', 'findPerson', search=MARK)
    work.submit(page, 'objectors', 'add', partyId_input=who)
    check('but not twice', 'already on the list' in work.text and one('count(*)', 'objection_party', f"objection_id = '{obj}'") == '1')
    work.get(page).submit(page, 'timeline', 'save', comment='Phoned the objector')
    check('an event goes on the timeline under the user\'s name', 'Phoned the objector' in work.text and 'zw_work' in row(work, 'Phoned') and one('username', 'objection_comment', f"objection_id = '{obj}'") == 'zw_work')
    work.get(page).submit(page, 'timeline', 'save', comment='')
    check('an empty one is refused', 'Write the comment first' in work.text and one('count(*)', 'objection_comment', f"objection_id = '{obj}'") == '1')
    check('a colleague cannot change it', 'Phoned' in mate.get(page).text and not re.search('>(Change|Delete)<', row(mate, 'Phoned')))
    check('someone with the role for it can', re.search('>Change<', row(all_.get(page), 'Phoned')) is not None)
    press(work.get(page), 'timeline', 'Phoned', 'Change', page)
    work.submit(page, 'timeline', 'save', comment='Phoned, no answer')
    check('its author can change it', one('comment', 'objection_comment', f"objection_id = '{obj}'") == 'Phoned, no answer', work.url)
    work.get(page).submit(page, 'timeline', 'save', comment='Second entry')
    press(work, 'timeline', 'Phoned', 'Change', page)
    press(work, 'timeline', 'Second entry', 'Change', page)
    check('Change on a second entry shows that one', Inputs(work.raw).values['timeline:comment'].strip() == 'Second entry', Inputs(work.raw).values)
    press(work.get(page), 'timeline', 'Second entry', 'Delete', page)
    save_objection(work, obj, status_input='resolved', resolved_input='20/12/2026', resolution='Value reduced', authority_input='tribunal')
    check('the outcome is recorded', one("status_code || authority_code || resolution || resolution_date::date", 'objection', f"id = '{obj}'") == 'resolvedtribunalValue reduced2026-12-20', work.text[-300:])
    check('the objector and timeline are kept', one('count(*)', 'objection_party', f"objection_id = '{obj}'") + one('count(*)', 'objection_comment', f"objection_id = '{obj}'") == '11')
    save_objection(work, nr='OBJ 2', lodged_input='11/12/2026', property_input=owned[0][0])
    check('the list tells how many are open', '1 of 2 not settled yet' in work.get(olist).text)
    press(work, 'objections', 'OBJ 2', 'Delete', olist)
    check('an objection can be deleted', one('string_agg(nr, \',\')', 'objection', f"service_id = '{objections}'") == 'OBJ 1' and '1 Objection' in work.get(path).text)

    # Who may see and do what
    check('a viewer can read an objection but not change it', 'Value reduced' in view.get(page).text and 'objection:save' not in view.raw and 'timeline:save' not in view.raw)
    check('nor add to it by address', view.get(f'/objection.xhtml?task={objections}').status == 403 and view.get(path2).status == 403)
    noparty = Browser().login('zw_noparty').get(path2)
    check('without the roles for people, none can be searched for or made', noparty.status == 200 and 'person:search' not in noparty.raw and 'person:name' not in noparty.raw, noparty.status)
    check('a record cannot be opened through another task', view.get(f'/objection.xhtml?task={notify}&id={obj}').status == 404 and view.get(f'/notify.xhtml?task={notify}&id={obj}').status == 404)
    sql(f"UPDATE application.objection SET classification_code = '04SEC_Secret' WHERE id = '{obj}'")
    check('a secret objection is hidden', 'OBJ 1' not in view.get(olist).text and view.get(page).status == 404 and 'OBJ 1' in all_.get(olist).text)
    sql(f"UPDATE application.objection SET classification_code = NULL WHERE id = '{obj}'; UPDATE application.application SET classification_code = '04SEC_Secret' WHERE id = '{job}'")
    check('the tasks of a secret job are hidden', [view.get(p).status for p in (olist, list_, page)] == [404] * 3 and all_.get(page).status == 200)
    sql(f"UPDATE application.application SET classification_code = NULL WHERE id = '{job}'")

    # Completing
    late = Browser().login('zw_work').get(page)
    work.get(path)
    press(work, 'tasks', 'Manage Objections', 'Complete', path)
    check('the task can be completed', status(objections) == 'completed', work.text[-300:])
    check('after that it can only be read', 'cannot be changed now' in work.get(olist).text and '>Delete<' not in work.raw)
    late.submit(page, 'timeline', 'save', comment='Too late')
    check('even from a page opened before', 'This task cannot be changed now' in late.text and one('count(*)', 'objection_comment', f"objection_id = '{obj}'") == '1')
    work.get(path)
    press(work, 'tasks', 'Manage Objections', 'Reopen', path)
    check('it can be reopened', status(objections) == 'pending')
    stale = Browser().login('zw_work').get(path)
    sql(f"UPDATE application.application SET status_code = 'completed' WHERE id = '{job}'")
    press(stale, 'tasks', 'Manage Objections', 'Complete', path)
    check('nothing can be done to the tasks of a finished job', status(objections) == 'pending' and 'Only a lodged job can be changed' in stale.text, stale.text[-300:])
finally:
    sql(f"""CREATE TEMP TABLE j AS SELECT id, contact_person_id p FROM application.application WHERE description = '{MARK}';
        CREATE TEMP TABLE who AS SELECT p AS id FROM j WHERE p IS NOT NULL UNION SELECT id FROM party.party WHERE name LIKE '{MARK}%';
        CREATE TEMP TABLE a AS SELECT address_id id FROM party.party WHERE id IN (SELECT id FROM who) AND address_id IS NOT NULL;
        DELETE FROM application.application_property WHERE application_id IN (SELECT id FROM j); DELETE FROM application.service WHERE application_id IN (SELECT id FROM j);
        DELETE FROM source.source WHERE reference_nr = '{MARK}'; DELETE FROM application.application WHERE id IN (SELECT id FROM j);
        DELETE FROM party.party WHERE id IN (SELECT id FROM who); DELETE FROM address.address WHERE id IN (SELECT id FROM a)""")
    clean()
finish()

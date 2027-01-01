#!/usr/bin/env python3
"""Tests the public display task: displays, their dates, status and documents, the objection period, the warning at completion, the list of kinds,
and lists of properties on a job with many. It makes its own properties and jobs, and removes them. Usage: displays.py <base url> <command that runs psql on the trial database> ..."""
import datetime
from trial import *

CODE = 'zp' + secrets.token_hex(4)
MARK = 'zp test ' + CODE
MANY = 65
WORK = ['ApplnView', 'ApplnEdit', 'StartService', 'CompleteService', 'RevertService', 'publicDisplay', 'slNotify', 'slObjection', 'PartySave', 'PartySearch']
make_users({'zp_all': ('true', None), 'zp_work': ('true', WORK), 'zp_view': ('true', ['ApplnView']), 'zp_ref': ('true', ['ApplnView', 'ManageRefdata'])})
today = datetime.date.fromisoformat(sql('SELECT current_date'))
day = lambda n: (today + datetime.timedelta(n)).strftime('%d/%m/%Y')
shown = lambda n: f'{(today + datetime.timedelta(n)).day} ' + (today + datetime.timedelta(n)).strftime('%b %Y')


def one(columns, table, where):
    return sql(f'SELECT {columns} FROM application.{table} WHERE {where}')


def rows(user, *texts):
    return [r for r in re.findall(r'<tr[^>]*>.*?</tr>', user.raw, re.S) if all(t in unescape(r) for t in texts)]


def press(user, path, form, label, *texts):
    """Presses the button with this label in the row that has these texts."""
    b = re.search(r'name="%s:([^"]+)"[^>]*>(?:(?!</button>).)*?>%s<' % (form, label), (rows(user, *texts) or [''])[0], re.S)
    return user.submit(path, form, b.group(1)) if b else None


def last(task):
    return one('id', 'public_display_item', f"service_id = '{task}' ORDER BY change_time DESC LIMIT 1")


def count(task):
    return one('count(*)', 'public_display_item', f"service_id = '{task}'")


def make_job(*tasks):
    for code in tasks:
        (all_.get('/job-edit.xhtml') if code == tasks[0] else all_).submit('/job-edit.xhtml', 'job', 'addTask', task_input=code)
    all_.submit('/job-edit.xhtml', 'job', 'addProperty', firstPart=CODE, lastPart='1')
    all_.submit('/job-edit.xhtml', 'job', 'save', description=MARK, name='Zed', lastName='Displays', address='1 Test Street', gender_input='female', email=f'{CODE}@example.org')
    job = all_.url.split('id=')[-1]
    if one('assignee_id', 'application', f"id = '{job}'") == '':
        all_.get(f'/job.xhtml?id={job}').submit(f'/job.xhtml?id={job}', 'tasks', 'assign')
    return job


def service(job, code):
    return one('id', 'service', f"application_id = '{job}' AND request_type_code = '{code}'")


try:
    sql(f"""INSERT INTO administrative.ba_unit (id, name_firstpart, name_lastpart, status_code, change_user) SELECT '{CODE}p' || i, '{CODE}', i, 'current', 'zp' FROM generate_series(1, {MANY}) i;
        INSERT INTO party.party (id, type_code, name, last_name, change_user) VALUES ('{CODE}ann', 'naturalPerson', 'Ann', '{CODE} Owner', 'zp');
        INSERT INTO administrative.rrr (id, ba_unit_id, nr, type_code, status_code, is_primary, transaction_id, change_user) SELECT '{CODE}r1', '{CODE}p1', '{CODE}1', 'ownership', 'current', true, min(id), 'zp' FROM transaction.transaction;
        INSERT INTO administrative.party_for_rrr (rrr_id, party_id, change_user) VALUES ('{CODE}r1', '{CODE}ann', 'zp')""")
    all_, work, view, ref = [Browser().login('zp_' + u) for u in ('all', 'work', 'view', 'ref')]
    job = make_job('publicDisplay', 'slNotify', 'slObjection')
    path, task = f'/job.xhtml?id={job}', service(job, 'publicDisplay')
    new, dlist = f'/display.xhtml?task={task}', f'/display-list.xhtml?task={task}'
    page = lambda item: f'{new}&id={item}'
    save = lambda user, where, **f: user.submit(where, 'display', 'save', **f)

    # Starting
    check('a display cannot be recorded before the task is started', work.get(new).status == 403)
    check('the list says so', 'cannot be changed now' in work.get(dlist).text and 'displays:add' not in work.raw)
    check('the task has its right name', rows(work.get(path), 'Manage Public Display'))
    press(work, path, 'tasks', 'Start', 'Manage Public Display')
    check('Start opens the list', '/display-list.xhtml' in work.url and 'No displays recorded yet' in work.text, work.url)

    # Recording
    work.get(new)
    offered = re.search(r'<select[^>]*name="display:type_input".*?</select>', work.raw, re.S).group(0)
    check('the kinds of display are offered, with the new ones', all(f'value="{c}"' in offered for c in ('gazette', 'newspaper', 'website', 'noticeboard', 'radio')))
    check('a new one starts as Proposed', Inputs(work.raw).values['display:status_input'] == 'proposed')
    save(work, new, place='Nowhere')
    check('a kind is needed', 'Choose what kind of display' in work.text and count(task) == '0', work.text[-300:])
    for name, dates in (('it cannot end before it starts', {'from_input': day(0), 'to_input': day(-1)}), ('nor end without a start', {'to_input': day(1)})):
        save(work.get(new), new, type_input='gazette', **dates)
        check(name, 'do not let it end before that' in work.text and count(task) == '0', work.text[-300:])
    save(work.get(new), new, type_input='gazette', from_input='31/31/2027')
    check('a date that does not exist is explained', 'must look like' in work.text and count(task) == '0')
    save(work.get(new), new, type_input='noticeboard', place='Council <b>office</b>', nr='D 1', from_input=day(-3), to_input=day(3), status_input='ready', description='First floor')
    first = last(task)
    check('it is saved and listed', '/display-list.xhtml' in work.url and rows(work, 'Noticeboard or poster', 'Council <b>office</b>', 'D 1', shown(-3), shown(3), 'Ready'), work.text[-400:])
    check('its text is shown as plain text', '<b>office' not in work.raw)
    check('dates and place are stored', one("place || display_from::date || display_to::date || status_code", 'public_display_item', f"id = '{first}'") == f'Council <b>office</b>{today - datetime.timedelta(3)}{today + datetime.timedelta(3)}ready')
    check('the job notes how many there are', one('action_notes', 'service', f"id = '{task}'") == '1 Display Item')

    # How each stands today
    for nr, status, start, end, text in (('S 1', 'ready', -9, -1, 'Display ended'), ('S 2', 'ready', 2, 9, 'Not started yet'), ('S 3', 'ready', -2, None, 'On display now'), ('S 4', 'ready', 0, 0, 'On display now'),
                                         ('S 5', 'proposed', None, None, 'No dates yet'), ('S 6', 'proposed', -2, 2, 'not marked Ready'), ('S 7', 'beingPreped', -9, -2, 'not marked Ready'), ('S 8', 'withdrawn', -1, 5, 'Withdrawn')):
        save(work.get(new), new, type_input='newspaper', place='Solomon Star', nr=nr, status_input=status, from_input='' if start is None else day(start), to_input='' if end is None else day(end))
        check(f'{status}, {start} to {end}: {text}', rows(work, nr, text), (rows(work, nr) or [work.text[-300:]])[0])
    check('the list counts what is not finished', '7 of 9 not finished yet' in work.text, re.findall(r'\d+ of \d+ not', work.text))
    order = [work.text.index(f'>{nr}<') for nr in ('S 1', 'D 1', 'S 2', 'S 5')]
    check('in order of the first date, without a date last', order == sorted(order), order)

    # Changing, and two people at once
    other = Browser().login('zp_all').get(page(first))
    save(work.get(page(first)), page(first), place='Council office')
    check('it can be changed', one('place', 'public_display_item', f"id = '{first}'") == 'Council office' and rows(work, 'D 1', 'Council office'))
    save(other, page(first), place='Somewhere else')
    check('someone with the old page open does not overwrite it', one('place', 'public_display_item', f"id = '{first}'") == 'Council office', other.text[-300:])
    check('the change is in the history', one('place', 'public_display_item_historic', f"id = '{first}'") == 'Council <b>office</b>')

    # Documents of the job
    add = f'/document-add.xhtml?id={job}'
    all_.get(add)
    all_.submit(add, 'document', 'save', files={'file': ('board.pdf', b'%PDF-1.4\n%%EOF\n')}, type_input='notice', date_input='24/12/2026', reference=CODE, description='Photo of the board')
    work.get(page(first))
    source = re.findall(r'name="display:documents"[^>]*value="([^"]+)"|value="([^"]+)"[^>]*name="display:documents"', work.raw)
    check('a document of the job can be ticked', source, all_.text[-300:])
    source = ''.join(source[0]) if source else ''
    save(work, page(first), documents=source)
    check('and is linked', one('source_id', 'public_display_item_uses_source', f"public_display_item_id = '{first}'") == source and re.search(r'>1</td>', rows(work, 'D 1')[0]))
    save(work.get(page(first)), page(first), documents='made-up')
    check('something that was not offered is not linked', one("coalesce(string_agg(source_id, ','), '')", 'public_display_item_uses_source', f"public_display_item_id = '{first}'") in (source, ''))

    # The objection period: a person chooses the date, and saves it
    press(work.get(dlist), dlist, 'displays', 'Start objections on this date', 'D 1')
    filled = Inputs(work.raw).values
    check('the button fills in the start date', filled.get('period:start_input') == day(-3) and 'Nothing is saved yet' in work.text, filled)
    check('and saves nothing by itself', one('count(*)', 'objection_period', f"application_id = '{job}'") == '0')
    work.submit(dlist, 'period', 'save', length='28', unit_input='day')
    check('saving sets the period', one('start_date::date || closing_date::text', 'objection_period', f"application_id = '{job}'").startswith(f'{today - datetime.timedelta(3)}{today + datetime.timedelta(25)}'), work.text[-300:])
    press(work.get(dlist), dlist, 'displays', 'Start objections on this date', 'S 2')
    work.submit(dlist, 'period', 'save')
    check('another date gives another closing date', one('closing_date::date', 'objection_period', f"application_id = '{job}'") == str(today + datetime.timedelta(30)), work.text[-300:])
    save(work.get(page(first)), page(first), from_input=day(-5))
    check('changing a display does not change the period', one('start_date::date', 'objection_period', f"application_id = '{job}'") == str(today + datetime.timedelta(2)))
    check('a display without dates has no such button', 'Start objections' not in rows(work.get(dlist), 'S 5')[0])

    # Who may do what
    view.get(dlist)
    check('someone who may only view jobs sees the list, and nothing to press', view.status == 200 and rows(view, 'D 1') and not any(w in view.text for w in ('Record a display', 'Delete', 'Start objections')))
    check('and one display, without Save', view.get(page(first)).status == 200 and 'display:save' not in view.raw)
    check('but not a new one', view.get(new).status == 403)
    view.get(page(first)).post(page(first), 'display', save='', place='Hacked')
    check('saving all the same is refused', one('place', 'public_display_item', f"id = '{first}'") == 'Council office')
    notify, objections = service(job, 'slNotify'), service(job, 'slObjection')
    check('a display is not found under another task', work.get(f'/display.xhtml?task={notify}&id={first}').status == 404 and work.get(f'/display.xhtml?task={task}&id=none').status == 404)
    sql(f"UPDATE application.public_display_item SET classification_code = '05SEC_TopSecret' WHERE id = '{first}'")
    check('a classified display is not shown to those not cleared', not rows(work.get(dlist), 'D 1') and work.get(page(first)).status == 404 and rows(all_.get(dlist), 'D 1'))
    sql(f"UPDATE application.public_display_item SET classification_code = NULL WHERE id = '{first}'")

    # Deleting and completing
    press(work.get(dlist), dlist, 'displays', 'Delete', 'S 5')
    check('a display can be deleted, and the history keeps it', count(task) == '8' and not rows(work, 'S 5') and one('count(*)', 'public_display_item_historic', f"nr = 'S 5' AND service_id = '{task}' AND change_action = 'd'") == '1')
    press(work.get(path), path, 'tasks', 'Complete', 'Manage Public Display')
    check('completing with displays unfinished is allowed, with a warning', one('status_code', 'service', f"id = '{task}'") == 'completed' and 'not finished yet: 6 of 8' in work.text, work.text[-500:])
    check('then nothing can be changed', 'Delete' not in work.get(dlist).text and work.get(new).status == 403 and 'display:save' not in work.get(page(first)).raw)
    press(work.get(path), path, 'tasks', 'Reopen', 'Manage Public Display')
    check('it can be reopened', rows(work, 'Manage Public Display', 'Complete'), work.text[-300:])
    sql(f"UPDATE application.service SET status_code = 'pending' WHERE id = '{task}'; UPDATE application.public_display_item SET status_code = 'ready', display_from = current_date - 9, display_to = current_date - 1 WHERE service_id = '{task}' AND nr <> 'S 8'")
    press(work.get(path), path, 'tasks', 'Complete', 'Manage Public Display')
    check('with all ended or withdrawn there is no warning', one('status_code', 'service', f"id = '{task}'") == 'completed' and 'not finished yet' not in work.text)

    # The list of kinds
    codes = '/code-lists.xhtml?list=DISPLAY_TYPE'
    ref.get(codes).submit(codes, 'codes', 'save', name=f'Market {CODE}', code=CODE)
    check('a kind of display can be added on screen', one('display_value', 'public_display_type', f"code = '{CODE}'").endswith(f'Market {CODE}'), ref.text[-300:])
    job2 = make_job('publicDisplay')
    task2, path2 = service(job2, 'publicDisplay'), f'/job.xhtml?id={job2}'
    press(work.get(path2), path2, 'tasks', 'Start', 'Manage Public Display')
    new2 = f'/display.xhtml?task={task2}'
    check('and is offered at once', f'Market {CODE}' in work.get(new2).text)
    save(work, new2, type_input=CODE)
    sql(f"UPDATE application.public_display_type SET status = 'x' WHERE code = '{CODE}'")
    check('switched off, only a display that has it keeps it', f'value="{CODE}"' not in work.get(new2).raw and Inputs(work.get(f'{new2}&id={last(task2)}').raw).values['display:type_input'] == CODE)

    # A job with many properties
    sql(f"""INSERT INTO application.application_property (id, application_id, name_firstpart, name_lastpart, ba_unit_id, change_user)
        SELECT '{CODE}a' || i, '{job}', '{CODE}', i, '{CODE}p' || i, 'zp' FROM generate_series(2, {MANY}) i""")
    listed = lambda user, form: len(re.findall(r'<tr[^>]*data-ri=', user.raw[user.raw.index(f'id="{form}"'):].split('</table>')[0]))
    work.get(path)
    check('the job page shows 50 properties at a time', listed(work, 'land:properties') == 50 and f'{MANY} of {MANY}' in work.text, listed(work, 'land:properties'))
    work.submit(path, 'land', 'findProperties', propertySearch=f' {CODE} 64'.upper())
    check('and finds one by its reference', listed(work, 'land:properties') == 1 and f'1 of {MANY}' in work.text)
    edit = f'/job-edit.xhtml?id={job}'
    check('so does the page to change the job', listed(all_.get(edit), 'job:propertyList') == 50)
    all_.submit(edit, 'job', 'addProperty', firstPart=CODE, lastPart='new')
    check('where a new one comes first', f'{CODE} new' in rows(all_, 'Remove')[len(rows(all_, 'Remove')) - 50])
    all_.submit(edit, 'job', 'findProperties', propertySearch=f'{CODE} 64')
    press(all_, edit, 'job', 'Remove', f'{CODE} 64')
    all_.submit(edit, 'job', 'save')
    names = one("string_agg(name_lastpart, ',')", 'application_property', f"application_id = '{job}'").split(',')
    check('removing one found, and adding one, leaves the others alone', len(names) == MANY and '64' not in names and 'new' in names and '63' in names, len(names))
    for name, t in (('Manage Notifications', notify), ('Manage Objections', objections)):
        press(work.get(path), path, 'tasks', 'Start', name)
    nlist = f'/notify-list.xhtml?task={notify}'
    work.get(nlist).submit(nlist, 'notify', 'find')
    who = f"/notify.xhtml?task={notify}&id=" + one('id', 'notify', f"service_id = '{notify}'")
    boxes = lambda: re.findall(r'type="checkbox"', work.raw.split('id="person:land"')[1].split('Documents</h2>')[0])
    linked = lambda: one("string_agg(p.ba_unit_id, ',' ORDER BY p.ba_unit_id)", 'notify_property p JOIN application.notify n ON n.id = p.notify_id', f"n.service_id = '{notify}'")
    work.get(who)
    check('a person to notify shows only their own properties to tick', len(boxes()) == 1, len(boxes()))
    work.submit(who, 'person', 'findProperties', propertySearch=f'{CODE} 65', properties=f'{CODE}p1')
    check('another one of the job is found and ticked', '1 property found, and ticked' in work.text, work.text[-300:])
    work.submit(who, 'person', 'save', properties=[f'{CODE}p1', f'{CODE}p65'])
    check('and saved with the first', linked() == f'{CODE}p1,{CODE}p65', linked())
    work.get(who).submit(who, 'person', 'findProperties', propertySearch=CODE, properties=[f'{CODE}p1', f'{CODE}p65'])
    check('many found are added 20 at a time', 'The first 20 not listed yet' in work.text, work.text[-300:])
    onew = f'/objection.xhtml?task={objections}'
    work.get(onew)
    check('an objection does not list them all', f'value="{CODE}p' not in work.raw.split('id="objection:about"')[1] and 'Too many on this job to list' in work.text)
    work.submit(onew, 'objection', 'findProperty', propertySearch=f'{CODE} 65')
    check('but finds one', Inputs(work.raw).values['objection:property_input'] == f'{CODE}p65', work.text[-300:])
finally:
    sql(f"""CREATE TEMP TABLE j AS SELECT id, contact_person_id p FROM application.application WHERE description = '{MARK}';
        CREATE TEMP TABLE d AS SELECT source_id id FROM application.application_uses_source WHERE application_id IN (SELECT id FROM j);
        CREATE TEMP TABLE a AS SELECT address_id id FROM party.party WHERE id IN (SELECT p FROM j) AND address_id IS NOT NULL;
        CREATE TEMP TABLE f AS SELECT ext_archive_id id FROM source.source WHERE id IN (SELECT id FROM d);
        DELETE FROM application.application_property WHERE application_id IN (SELECT id FROM j); DELETE FROM application.service WHERE application_id IN (SELECT id FROM j); DELETE FROM application.application WHERE id IN (SELECT id FROM j);
        DELETE FROM source.source WHERE id IN (SELECT id FROM d); DELETE FROM document.document WHERE id IN (SELECT id FROM f);
        DELETE FROM application.public_display_type WHERE code = '{CODE}';
        DELETE FROM administrative.party_for_rrr WHERE rrr_id LIKE '{CODE}%'; DELETE FROM administrative.rrr WHERE id LIKE '{CODE}%'; DELETE FROM administrative.ba_unit WHERE id LIKE '{CODE}%';
        DELETE FROM party.party WHERE id IN (SELECT p FROM j) OR id LIKE '{CODE}%'; DELETE FROM address.address WHERE id IN (SELECT id FROM a)""")
    clean()
finish()

#!/usr/bin/env python3
"""Tests the valuations task: recording, changing and deleting valuations, who may see them, their amounts and their documents, and changing that, all valuations of a property, and the list of types.
It makes its own properties and jobs, and removes them. Usage: valuations.py <base url> <command that runs psql on the trial database> ..."""
from trial import *

CODE = 'zv' + secrets.token_hex(4)
MARK = 'zv test ' + CODE
WORK = ['ApplnView', 'ApplnEdit', 'StartService', 'CompleteService', 'RevertService', 'slValuation', 'publicDisplay']
make_users({'zv_all': ('true', None), 'zv_work': ('true', WORK + ['03SEC_Confidential']), 'zv_low': ('true', WORK), 'zv_class': ('true', WORK + ['03SEC_Confidential', 'ChangeSecClass']),
            'zv_view': ('true', ['ApplnView', '03SEC_Confidential']), 'zv_look': ('true', ['ApplnView', 'BaunitSearch', '03SEC_Confidential']), 'zv_find': ('true', ['BaunitSearch']), 'zv_ref': ('true', ['ApplnView', 'ManageRefdata'])})


def rows(user, *texts):
    return [r for r in re.findall(r'<tr[^>]*>.*?</tr>', user.raw, re.S) if all(t in unescape(r) for t in texts)]


def press(user, path, form, label, *texts):
    b = re.search(r'name="%s:([^"]+)"[^>]*>(?:(?!</button>).)*?>%s<' % (form, label), (rows(user, *texts) or [''])[0], re.S)
    return user.submit(path, form, b.group(1)) if b else None


def val(columns, where):
    return sql(f'SELECT {columns} FROM administrative.valuation WHERE {where}')


def service(job, code):
    return sql(f"SELECT id FROM application.service WHERE application_id = '{job}' AND request_type_code = '{code}'")


def make_job(*tasks, last):
    for code in tasks:
        (all_.get('/job-edit.xhtml') if code == tasks[0] else all_).submit('/job-edit.xhtml', 'job', 'addTask', task_input=code)
    for part in last:
        all_.submit('/job-edit.xhtml', 'job', 'addProperty', firstPart=CODE, lastPart=part)
    all_.submit('/job-edit.xhtml', 'job', 'save', description=MARK, name='Zed', lastName='Values', address='1 Test Street', gender_input='female', email=f'{CODE}@example.org')
    job = all_.url.split('id=')[-1]
    if sql(f"SELECT assignee_id FROM application.application WHERE id = '{job}'") == '':
        all_.get(f'/job.xhtml?id={job}').submit(f'/job.xhtml?id={job}', 'tasks', 'assign')
    return job


try:
    sql(f"INSERT INTO administrative.ba_unit (id, name_firstpart, name_lastpart, status_code, change_user) SELECT '{CODE}p' || i, '{CODE}', i, 'current', 'zv' FROM generate_series(1, 4) i;"
        f"UPDATE administrative.ba_unit SET classification_code = '05SEC_TopSecret' WHERE id = '{CODE}p4'")
    all_, work, low, cls, view, look, find, ref = [Browser().login('zv_' + u) for u in ('all', 'work', 'low', 'class', 'view', 'look', 'find', 'ref')]
    job = make_job('slValuation', 'publicDisplay', last=('1', '2', 'none', '4'))
    path, task = f'/job.xhtml?id={job}', service(job, 'slValuation')
    new, vlist = f'/valuation.xhtml?task={task}', f'/valuation-list.xhtml?task={task}'
    page = lambda v: f'{new}&id={v}'
    save = lambda user, where, **f: user.submit(where, 'valuation', 'save', **f)
    byref = lambda nr: val('id', f"nr = '{CODE} {nr}'")
    count = lambda: sql(f"SELECT count(*) FROM administrative.valuation WHERE ba_unit_id LIKE '{CODE}p%'")

    # Starting
    check('a valuation cannot be recorded before the task is started', work.get(new).status == 403)
    check('the list says so', 'cannot be changed now' in work.get(vlist).text and 'valuations:add' not in work.raw)
    check('looking at the list makes no transaction', sql(f"SELECT count(*) FROM transaction.transaction WHERE from_service_id = '{task}'") == '0')
    press(work.get(path), path, 'tasks', 'Start', 'Manage Valuations')
    check('Start opens the list', '/valuation-list.xhtml' in work.url and 'No valuations recorded yet' in work.text, work.url)
    check('without documents on the job it says what to do', 'The job has no documents' in work.get(new).text)
    add = f'/document-add.xhtml?id={job}'
    for name in ('report', 'plan'):
        all_.get(add).submit(add, 'document', 'save', files={'file': (name + '.pdf', b'%PDF-1.4\n%%EOF\n')}, type_input='valuation', date_input='24/12/2026', reference=CODE, description=name)
    doc = lambda name: sql(f"SELECT s.id FROM source.source s JOIN application.application_uses_source u ON u.source_id = s.id WHERE u.application_id = '{job}' AND s.description = '{name}'")
    report, plan = doc('report'), doc('plan')

    # What is needed
    work.get(new)
    offered = re.search(r'<select[^>]*name="valuation:type_input".*?</select>', work.raw, re.S).group(0)
    check('the six types of SOLA are offered', all(f'value="{c}"' in offered for c in ('mass', 'market', 'valueInUse', 'investment', 'insurable', 'liquidation')))
    check('so are the properties of the job', f'value="{CODE}p1"' in work.raw and f'value="{CODE}p2"' in work.raw and f'value="{CODE}p3"' not in work.raw)
    good = dict(property_input=f'{CODE}p1', nr=f'{CODE} A', amount='310,000.50', date_input='01/11/2026', type_input='market', description='Kerb <b>side</b>', valuer='Vera <i>Valuer</i>', documents=report)
    for name, change, text in (('a property', {'property_input': ''}, 'Choose the property'), ('a reference', {'nr': ' '}, 'Fill in the reference'), ('a date', {'date_input': ''}, 'Fill in the reference, the date'),
                               ('a type', {'type_input': ''}, 'Fill in the reference, the date and the type'), ('an amount', {'amount': ''}, 'Fill in the amount'), ('a document', {'documents': []}, 'Tick at least one document')):
        save(work.get(new), new, **(good | change))
        check(f'{name} is needed', text in work.text and count() == '0', work.text[-300:])
    for wrong in ('310abc', '-5', '1.234', '1,00', '1e5', '31O000'):
        save(work.get(new), new, **(good | {'amount': wrong}))
        check(f'the amount {wrong} is refused', 'Fill in the amount' in work.text and count() == '0', work.text[-300:])
    save(work.get(new), new, **(good | {'date_input': '31/31/2026'}))
    check('a date that does not exist is explained', 'must look like' in work.text and count() == '0')
    save(work.get(new), new, **(good | {'documents': 'made-up'}))
    check('a document that was not offered is not accepted', '/valuation-list.xhtml' not in work.url and count() == '0', work.url)

    # Recording
    save(work.get(new), new, **good)
    a = byref('A')
    check('it is saved and listed', '/valuation-list.xhtml' in work.url and rows(work, f'{CODE} A', f'{CODE} 1', '310,000.50', '1 Nov 2026', 'Market', '>1<'), work.text[-500:])
    check('its text is shown as plain text', '<b>side' not in work.raw and '<i>Val' not in work.raw)
    check('the valuer is stored and listed', val('source', f"id = '{a}'") == 'Vera <i>Valuer</i>' and rows(work, f'{CODE} A', 'Vera <i>Valuer</i>'))
    check('amount, date and type are stored', val("amount || '|' || valuation_date::date || '|' || type_code || '|' || ba_unit_id", f"id = '{a}'") == f'310000.50|2026-11-01|market|{CODE}p1')
    check('it belongs to the transaction of the task', val('transaction_id', f"id = '{a}'") == sql(f"SELECT id FROM transaction.transaction WHERE from_service_id = '{task}'") != '')
    check('and has its document', sql(f"SELECT string_agg(source_id, ',') FROM administrative.source_describes_valuation WHERE valuation_id = '{a}'") == report)
    check('the amount comes back as it was typed', Inputs(work.get(page(a)).raw).values['valuation:amount'] == '310,000.5', Inputs(work.raw).values.get('valuation:amount'))
    check('the value typed for the property on the job stays as it was', sql(f"SELECT coalesce(max(total_value), 0) FROM application.application_property WHERE application_id = '{job}'") in ('0', '0.00'))
    work.get(new).submit(new, 'valuation', 'findProperty', propertySearch=f'{CODE} 3')
    check('a property that is not on the job can be found', '1 property found, and chosen' in work.text and Inputs(work.raw).values['valuation:property_input'] == f'{CODE}p3', work.text[-300:])
    save(work, new, **(good | {'property_input': f'{CODE}p3', 'nr': f'{CODE} B', 'amount': '0', 'type_input': 'mass', 'date_input': '01/11/2021'}))
    check('and valued, also at nothing', val('ba_unit_id || amount', f"nr = '{CODE} B'") == f'{CODE}p30.00', work.text[-300:])
    work.get(new).submit(new, 'valuation', 'findProperty', propertySearch=f'{CODE} 4')
    check('a property the user may not see is not found', 'Nothing found' in work.text, work.text[-300:])
    save(work.get(new), new, **(good | {'nr': f'{CODE} C', 'amount': '250000', 'date_input': '01/11/2021'}))
    check('a property can have several valuations in one job', count() == '3')

    # Changing, and two people at once
    other = Browser().login('zv_all').get(page(a))
    save(work.get(page(a)), page(a), amount='320000', documents=[report, plan])
    check('it can be changed', val('amount', f"id = '{a}'") == '320000.00' and rows(work, f'{CODE} A', '320,000.00', '>2<'), work.text[-300:])
    save(other, page(a), amount='1', documents=report)
    check('someone with the old page open does not overwrite it', val('amount', f"id = '{a}'") == '320000.00' and 'Someone else has changed this' in other.text, other.text[-300:])
    check('the change is in the history', sql(f"SELECT amount FROM administrative.valuation_historic WHERE id = '{a}' ORDER BY rowversion LIMIT 1") == '310000.50')
    check('a saved valuation keeps its property', 'valuation:property_input' not in work.get(page(a)).raw)
    save(work.get(page(a)), page(a), property_input=f'{CODE}p2', documents=report)
    check('also if another is sent', val('ba_unit_id', f"id = '{a}'") == f'{CODE}p1')
    check('a document can be taken off', sql(f"SELECT string_agg(source_id, ',') FROM administrative.source_describes_valuation WHERE valuation_id = '{a}'") == report)
    save(work.get(page(a)), page(a), documents=[])
    check('but not the last one', 'Tick at least one document' in work.text and sql(f"SELECT count(*) FROM administrative.source_describes_valuation WHERE valuation_id = '{a}'") == '1')

    # Confidential from the start: the valuation, its amount and its documents
    level = lambda v: val("coalesce(classification_code, '-') || '|' || coalesce(redact_code, '-')", f"id = '{v}'")
    dlevel = lambda d: sql(f"SELECT coalesce(classification_code, '-') FROM source.source WHERE id = '{d}'")
    c = byref('C')
    check('a new valuation is confidential, whoever records it', all(level(v) == '03SEC_Confidential|-' for v in (a, byref('B'), c)), level(a))
    check('and so are its documents, also one added later', dlevel(report) == dlevel(plan) == '03SEC_Confidential', dlevel(plan))
    check('the form says so', 'A new valuation is Confidential' in work.get(new).text)
    check('without clearance the list is empty, and says why nothing can be recorded', not rows(low.get(vlist), CODE) and 'To record one you need clearance' in low.text and 'valuations:add' not in low.raw)
    check('there is no form for a new one', low.get(new).status == 403)
    check('nor the valuation itself', low.get(page(a)).status == 404)
    file = f'/document?job={job}&source={report}'
    check('the document is not on their job page', report not in low.get(path).raw and report in work.get(path).raw, (report in low.raw, report in work.raw, work.status))
    check('a cleared user can open its file, they cannot', work.get(file).status == 200 and low.get(file).status == 404, (work.status, low.status))

    # Changing the level
    change = lambda user, v, code, why='Offer-back <b>claim</b>': user.get(page(v)).submit(page(v), 'levels', 'change', level_input=code, reason=why)
    log = lambda v: sql(f"SELECT count(*) FROM administrative.valuation_level_change WHERE valuation_id = '{v}'")
    check('without the role nobody changes a level, but they see what it is', 'levels:change' not in work.get(page(a)).raw and '<p id="level">Confidential</p>' in work.raw, work.raw[work.raw.find('id="level"')-20:][:120])
    cls.get(page(a))
    levels = re.search(r'<select[^>]*name="levels:level_input".*?</select>', cls.raw, re.S).group(0)
    check('with it, levels up to their own are offered', all(x in levels for x in ('01SEC', '02SEC', '03SEC')) and '04SEC' not in levels)
    change(cls, a, '', 'Why')
    check('a level is needed', 'Choose who may see the valuation, and give the reason' in cls.text and log(a) == '0')
    change(cls, a, '01SEC_Unrestricted', ' ')
    check('and a reason', 'give the reason' in cls.text and log(a) == '0' and level(a) == '03SEC_Confidential|-')
    change(cls, a, '05SEC_TopSecret')
    check('a level above their own is not accepted', level(a) == '03SEC_Confidential|-' and log(a) == '0')
    change(cls, a, '03SEC_Confidential')
    check('the level it has already is no change', 'has that level already' in cls.text and log(a) == '0', cls.text[-300:])
    sql(f"UPDATE source.source SET classification_code = NULL WHERE id = '{plan}'")
    change(cls, a, '01SEC_Unrestricted')
    check('it can be lifted, and the amount with it', level(a) == '-|01SEC_Unrestricted' and rows(low.get(vlist), f'{CODE} A', '320,000.00') and '320,000' in low.get(page(a)).raw, cls.text[-300:])
    check('a document that serves another valuation stays as strict as that one', dlevel(report) == '03SEC_Confidential' and '1 document has another level' in cls.text, cls.text[-900:-500])
    check('who, when and why are kept and shown', log(a) == '1' and rows(cls.get(page(a)), 'Test zv_class', 'Confidential', 'Everyone who can see the job', 'Offer-back <b>claim</b>') and '<b>claim' not in cls.raw, cls.text[-400:])
    save(low.get(page(a)), page(a), nr=f'{CODE} A2', documents=[])
    check('the hidden document still counts for someone who cannot see it', val('nr', f"id = '{a}'") == f'{CODE} A2' and sql(f"SELECT source_id FROM administrative.source_describes_valuation WHERE valuation_id = '{a}'") == report, low.text[-300:])
    change(cls, byref('B'), '01SEC_Unrestricted'); change(cls, c, '01SEC_Unrestricted', 'Court order')
    check('once no valuation needs it, the document is open too', dlevel(report) == '-' and '1 document has the same level' in cls.text and low.get(file).status == 200, cls.text[-900:-500])
    change(cls, c, '02SEC_Restricted')
    check('a level between is for the amount as well', level(c) == '02SEC_Restricted|02SEC_Restricted' and dlevel(report) == '02SEC_Restricted' and low.get(page(c)).status == 404 and rows(work.get(vlist), f'{CODE} C', '250,000.00'))
    sql(f"UPDATE source.source SET classification_code = '05SEC_TopSecret' WHERE id = '{report}'")
    change(cls, c, '01SEC_Unrestricted')
    check('a document with a higher level of its own, hidden from the user, keeps it', dlevel(report) == '05SEC_TopSecret' and '1 document has another level' in cls.text, cls.text[-900:-500])
    sql(f"UPDATE source.source SET classification_code = NULL WHERE id = '{report}'")
    old = Browser().login('zv_class').get(page(c))
    save(work.get(page(c)), page(c), description='Newer', documents=report)
    old.submit(page(c), 'levels', 'change', level_input='03SEC_Confidential', reason='Old page')
    check('someone with the old page open does not change it', 'Someone else has changed this' in old.text and level(c) == '-|01SEC_Unrestricted', old.text[-300:])
    save(work.get(page(a)), page(a), description='Changed', documents=report)
    check('an ordinary change keeps the level and the valuer', val("description || '|' || source", f"id = '{a}'") == 'Changed|Vera <i>Valuer</i>' and level(a) == '-|01SEC_Unrestricted')
    low.get(page(a)).post(page(a), 'levels', **{'levels:change': '', 'levels:level_input': '02SEC_Restricted', 'levels:reason': 'x'})
    check('sending a change without the role does nothing', level(a) == '-|01SEC_Unrestricted')

    # Valuations from before this, or from the desktop: open, but with the amount confidential
    sql(f"UPDATE administrative.valuation SET redact_code = NULL WHERE id IN ('{a}', '{c}')")
    low.get(vlist)
    check('without clearance the list hides such an amount', rows(low, f'{CODE} A', 'Restricted') and '320,000' not in low.text)
    check('and so does the valuation', '320' not in low.get(page(a)).text.split('id="valuation"')[1].split('Documents *')[0] and 'valuation:amount' not in low.raw)
    check('its level is explained', 'Everyone who can see the job (the amount: Confidential)' in low.text)
    save(low, page(a), amount='5', documents=report)
    check('saving without seeing the amount keeps it', val("nr || '|' || amount", f"id = '{a}'") == f'{CODE} A2|320000.00', low.text[-300:])
    sql(f"UPDATE administrative.valuation SET redact_code = '05SEC_TopSecret' WHERE id = '{a}'")
    check('a higher level on the amount is kept to', '320,000' not in work.get(vlist).text)
    check('and nobody opens an amount they may not see', 'levels:change' not in cls.get(page(a)).raw)
    sql(f"UPDATE administrative.valuation SET redact_code = NULL WHERE id = '{a}'")
    change(cls, a, '03SEC_Confidential', 'Negotiation')
    check('such a valuation can be made confidential, with its document', level(a) == '03SEC_Confidential|03SEC_Confidential' and dlevel(report) == '03SEC_Confidential' and not rows(low.get(vlist), f'{CODE} A2') and rows(low.get(vlist), f'{CODE} C'))

    # All valuations of a property
    prop = lambda n: f'/property-valuations.xhtml?id={CODE}p{n}'
    check('the job page links to the valuations of each property', prop(1)[1:] in work.get(path).text)
    check('but not for one without a record, or one the user may not see', len(re.findall('property-valuations', work.raw)) == 2, len(re.findall('property-valuations', work.raw)))
    shown = [r for r in rows(look.get(prop(1)), CODE) if 'href' in r or CODE in r]
    check('a property lists its valuations, the newest first', len(shown) == 2 and f'{CODE} A2' in shown[0] and f'{CODE} C' in shown[1], len(shown))
    check('with the valuer', 'Vera <i>Valuer</i>' in unescape(shown[0]))
    check('with no way to change them', not any(w in look.raw for w in ('>Delete<', '>Save<')))
    check('each opens under its task', f'valuation.xhtml?task={task}' in look.text)
    check('without clearance some or all is hidden', not rows(low.get(prop(1)), f'{CODE} A2') and rows(low, f'{CODE} C', 'Restricted') and '250,000' not in low.text)
    check('someone who may not see jobs gets no link to one', find.get(prop(1)).status == 200 and rows(find, f'{CODE} C') and 'valuation.xhtml?task' not in find.raw, find.status)
    check('without a role for it there is no such page, and no link', view.get(prop(1)).status == 403 and 'property-valuations' not in view.get(path).raw)
    check('a property that is not there or not for this user is not found', look.get(prop(99)).status == 404 and look.get(prop(4)).status == 404)
    check('a property without valuations says so', 'No valuations recorded' in look.get(prop(2)).text)
    job2 = make_job('slValuation', last=('1',))
    task2, path2 = service(job2, 'slValuation'), f'/job.xhtml?id={job2}'
    press(work.get(path2), path2, 'tasks', 'Start', 'Manage Valuations')
    check('the only property of a job is chosen', Inputs(work.get(f'/valuation.xhtml?task={task2}').raw).values['valuation:property_input'] == f'{CODE}p1')
    check('a valuation is not found under another task', work.get(f'/valuation.xhtml?task={task2}&id={a}').status == 404 and work.get(f"/valuation.xhtml?task={service(job, 'publicDisplay')}&id={a}").status == 404)

    # Only looking
    view.get(vlist)
    check('someone who may only view jobs sees the list, and nothing to press', view.status == 200 and rows(view, f'{CODE} C') and not any(w in view.text for w in ('Record a valuation', 'Delete')))
    check('but not a new one', view.get(new).status == 403)
    view.get(page(c)).post(page(c), 'valuation', save='', nr='Hacked')
    check('saving all the same is refused', val('nr', f"id = '{c}'") == f'{CODE} C')

    # Deleting and completing
    press(work.get(vlist), vlist, 'valuations', 'Delete', f'{CODE} B')
    check('a valuation can be deleted, and the history keeps it', count() == '2' and sql(f"SELECT count(*) FROM administrative.valuation_historic WHERE nr = '{CODE} B' AND change_action = 'd'") == '1')
    check('its document stays on the job', doc('report') == report)
    press(work.get(path), path, 'tasks', 'Complete', 'Manage Valuations')
    status = lambda: sql(f"SELECT status_code FROM application.service WHERE id = '{task}'")
    check('the task can be completed', status() == 'completed', work.text[-400:])
    check('then nothing can be changed', 'Delete' not in work.get(vlist).text and work.get(new).status == 403 and 'valuation:save' not in work.get(page(c)).raw)
    change(cls, a, '01SEC_Unrestricted', 'Court order')
    check('but the level can, also then', level(a) == '-|01SEC_Unrestricted', cls.text[-300:])
    sql(f"UPDATE application.application SET status_code = 'completed' WHERE id = '{job}'")
    change(cls, a, '03SEC_Confidential', 'Settled')
    check('and once the job is closed', level(a) == '03SEC_Confidential|03SEC_Confidential', cls.text[-300:])
    sql(f"UPDATE application.application SET status_code = 'lodged' WHERE id = '{job}'")
    press(work.get(path), path, 'tasks', 'Reopen', 'Manage Valuations')
    press(work.get(path), path, 'tasks', 'Start', 'Manage Valuations') if status() == 'lodged' else None
    check('and reopened, with its valuations', status() == 'pending' and count() == '2' and work.get(new).status == 200, status())

    # The list of types
    codes = '/code-lists.xhtml?list=VALUATION_TYPE'
    ref.get(codes).submit(codes, 'codes', 'save', name=f'Rent {CODE}', code=CODE)
    check('a type can be added on screen', f'value="{CODE}"' in work.get(new).raw, ref.text[-300:])
    save(work, new, **(good | {'property_input': f'{CODE}p2', 'nr': f'{CODE} D', 'type_input': CODE}))
    sql(f"UPDATE administrative.valuation_type SET status = 'x' WHERE code = '{CODE}'")
    check('switched off, only a valuation that has it keeps it', f'value="{CODE}"' not in work.get(new).raw and Inputs(work.get(page(byref('D'))).raw).values['valuation:type_input'] == CODE)
    press(ref.get(codes), codes, 'codes', 'Change', 'Market')
    ref.submit(codes, 'codes', 'save')
    check('changing a type keeps its other languages', sql("SELECT display_value FROM administrative.valuation_type WHERE code = 'market'").count('::::') > 1 and sql("SELECT status FROM administrative.valuation_type WHERE code = 'market'") == 'c')
finally:
    sql(f"""CREATE TEMP TABLE j AS SELECT id, contact_person_id p FROM application.application WHERE description = '{MARK}';
        CREATE TEMP TABLE d AS SELECT source_id id FROM application.application_uses_source WHERE application_id IN (SELECT id FROM j);
        CREATE TEMP TABLE a AS SELECT address_id id FROM party.party WHERE id IN (SELECT p FROM j) AND address_id IS NOT NULL;
        CREATE TEMP TABLE f AS SELECT ext_archive_id id FROM source.source WHERE id IN (SELECT id FROM d);
        DELETE FROM administrative.valuation_level_change WHERE change_user = 'zv_class';
        DELETE FROM administrative.valuation WHERE ba_unit_id LIKE '{CODE}p%';
        DELETE FROM transaction.transaction WHERE from_service_id IN (SELECT id FROM application.service WHERE application_id IN (SELECT id FROM j));
        DELETE FROM application.application_property WHERE application_id IN (SELECT id FROM j); DELETE FROM application.service WHERE application_id IN (SELECT id FROM j); DELETE FROM application.application WHERE id IN (SELECT id FROM j);
        DELETE FROM source.source WHERE id IN (SELECT id FROM d); DELETE FROM document.document WHERE id IN (SELECT id FROM f);
        DELETE FROM administrative.valuation_type WHERE code = '{CODE}'; DELETE FROM administrative.ba_unit WHERE id LIKE '{CODE}%';
        DELETE FROM party.party WHERE id IN (SELECT p FROM j); DELETE FROM address.address WHERE id IN (SELECT id FROM a)""")
    clean()
finish()

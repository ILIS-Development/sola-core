#!/usr/bin/env python3
"""Tests login, permissions, job search and opening a job against a running trial with DEMO data. It changes the trial database, and puts it back.
Usage: first_slice.py <base url> <command that runs psql on the trial database>"""
import zlib
from trial import *

USERS = {'zt_all': ('true', None), 'zt_view': ('true', ['ApplnView', 'DashbrdViewAssign']), 'zt_none': ('true', []),
         'zt_off': ('false', None), 'zt_old': ('true', ['ApplnView'])}

make_users(USERS)
# A second change, so that the old hash is also in the history; and a password last changed 100 days ago
sql("UPDATE system.appuser SET description = 'x' WHERE id LIKE 'zt\\_%'")
sql("""ALTER TABLE system.appuser DISABLE TRIGGER USER; UPDATE system.appuser SET change_time = now() - interval '100 days' WHERE id = 'zt_old';
    ALTER TABLE system.appuser ENABLE TRIGGER USER; UPDATE system.appuser_historic SET change_time = now() - interval '100 days' WHERE id = 'zt_old';""")
expiry_was = sql("SELECT active FROM system.setting WHERE name = 'pword-expiry-days'")
job, nr, contact = sql("""SELECT a.id, a.nr, a.contact_person_id FROM application.application a JOIN party.party p ON p.id = a.contact_person_id
    WHERE p.name IS NOT NULL AND EXISTS (SELECT 1 FROM application.service s WHERE s.application_id = a.id) ORDER BY a.nr LIMIT 1""").split('|')
assignee = sql(f"SELECT 'assignee_id = ' || quote_nullable(assignee_id) || ', assigned_datetime = ' || quote_nullable(assigned_datetime) FROM application.application WHERE id = '{job}'")
person = sql(f"SELECT name FROM party.party WHERE id = '{contact}'")

try:
    b = Browser().get('/jobs.xhtml')
    style = re.search(r'href="/[^/]+(/jakarta.faces.resource/sola.css[^"]*)"', Browser().get('/login.xhtml').text)
    sheet = Browser().get(style.group(1)) if style else None
    check('a changed style sheet gets a new address, so that browsers do not keep the old one', style and 'v=%x' % zlib.crc32(sheet.bytes) in style.group(1) and '.fields.wide' in sheet.text, style and style.group(1))
    check('without a login, the jobs page leads to the login page', b.url.endswith('/login.xhtml') and 'login:password' in b.text, b.url)
    b.get(f'/job.xhtml?id={job}')
    check('without a login, a job cannot be opened', nr not in b.text and 'login:password' in b.text)
    b.get('/WEB-INF/web.xml')
    check('server files are not served', b.status in (403, 404) or 'login:password' in b.text, b.status)

    check('wrong password refused', Browser().login('zt_all', 'wrong').refused)
    check('unknown user refused with the same message', Browser().login('zt_nobody').refused)
    check('inactive user refused', Browser().login('zt_off').refused)
    check('the stored hash is not accepted as a password', Browser().login('zt_all', OLD).refused)
    check('a failed login changes nothing', sql("SELECT count(*) FROM system.appuser_password WHERE appuser_id LIKE 'zt\\_%'") == '0')

    changed = sql("SELECT last_pword_change FROM system.user_pword_expiry WHERE uname = 'zt_old'")
    Browser().login('zt_old')
    check('upgrading a password does not reset its age', sql("SELECT last_pword_change FROM system.user_pword_expiry WHERE uname = 'zt_old'") == changed)
    sql("UPDATE system.setting SET active = true WHERE name = 'pword-expiry-days'")
    check('expired password refused', Browser().login('zt_old').refused)
    check('password still in date accepted', Browser().login('zt_view').inside)
    sql(f"UPDATE system.setting SET active = '{expiry_was}' WHERE name = 'pword-expiry-days'")

    b = Browser().get('/login.xhtml')
    before = b.session()
    b.post('/login.xhtml', 'login', user='zt_all', password=PW, go='')
    check('login works with a password stored the old way', b.inside, f'{b.status} {b.url}')
    check('a new session starts at login', b.session() != before)
    check('session cookie is hidden from scripts', all('httponly' in str(c._rest).lower() for c in b.jar if c.name == 'JSESSIONID'))
    check('pages are not kept or framed', b.headers['Cache-Control'] == 'no-store' and b.headers['X-Frame-Options'] == 'DENY')
    check('scripts are restricted', 'script-src' in (b.headers['Content-Security-Policy'] or ''), b.headers['Content-Security-Policy'])
    stored = sql("SELECT p.password_hash, u.passwd FROM system.appuser u JOIN system.appuser_password p ON p.appuser_id = u.id WHERE u.id = 'zt_all'")
    check('the password is now stored the new way', stored.startswith('pbkdf2-sha256$600000$') and stored.endswith('|*'))
    check('the old hash is gone, also from the history', sql("SELECT count(*) FROM system.appuser_historic WHERE id = 'zt_all' AND passwd <> '*'") == '0'
          and sql("SELECT count(*) FROM system.appuser_historic WHERE id = 'zt_all'") != '0')
    check('the next login works too', Browser().login('zt_all').inside)
    check('wrong password still refused after the upgrade', Browser().login('zt_all', 'wrong').refused)
    check('"*" is not a password', Browser().login('zt_all', '*').refused)

    b.find(nr=nr)
    check('search by job number finds the job', f'id={job}' in b.text)
    b.find()
    check('an empty search lists nothing', 'Fill in at least one box' in b.text and f'id={job}' not in b.text.split('id="search"')[1].split('id="assigned"')[0])
    b.find(nr="' OR 1=1 --")
    check('SQL typed into a search box does nothing', b.status == 200 and 'Fill in at least one box' in b.text)
    b.get(f'/job.xhtml?id={job}')
    check('the job opens with its number and contact', b.status == 200 and f'Job {nr}' in b.text and person in b.text, b.status)
    check('no code or expression shows on the page', '#{' not in b.text)
    b.get('/job.xhtml?id=nosuchjob')
    check('an unknown job gives "not found"', b.status == 404, b.status)

    none = Browser().login('zt_none')
    check('user without roles sees no jobs and no search', none.inside and 'id="assigned"' not in none.text and 'id="search"' not in none.text)
    none.get(f'/job.xhtml?id={job}')
    check('user without roles cannot open a job', none.status in (403, 500) and nr not in none.text, none.status)
    check('and is told why', 'Not allowed' in none.text, none.text[:200])

    view = Browser().login('zt_view')
    sql(f"UPDATE application.application SET classification_code = '04SEC_Secret' WHERE id = '{job}'")
    view.find(nr=nr)
    check('a secret job is not found by a user without clearance', f'id={job}' not in view.text)
    view.get(f'/job.xhtml?id={job}')
    check('nor can it be opened by its address', view.status == 404 and nr not in view.text, view.status)
    check('a cleared user can open it', nr in b.get(f'/job.xhtml?id={job}').text)
    sql(f"UPDATE application.application SET classification_code = NULL WHERE id = '{job}'")

    sql(f"UPDATE party.party SET redact_code = '02SEC_Restricted' WHERE id = '{contact}'")
    view.get(f'/job.xhtml?id={job}')
    check('a protected contact name is hidden on the job page', view.status == 200 and person not in view.text)
    check('a cleared user sees the name', person in b.get(f'/job.xhtml?id={job}').text)
    view.find(nr=nr)
    listed = view.text
    check('and in the job list', f'id={job}' in listed and person not in listed and 'Restricted' in listed)
    view.find(contact=person)
    check('searching for the protected name does not reveal the job', view.status == 200 and f'id={job}' not in view.text)
    b.find(nr=nr)
    check('a cleared user sees the name in the job list', person in b.text)
    b.find(contact=person)
    check('and can search for it', f'id={job}' in b.text)
    sql(f"UPDATE application.application SET assignee_id = 'zt_view', assigned_datetime = now() WHERE id = '{job}'")
    view.get('/jobs.xhtml')
    check('the assigned list hides the name too', f'id={job}' in view.text and person not in view.text)
    sql(f"UPDATE application.application SET {assignee} WHERE id = '{job}'")
    sql(f"UPDATE party.party SET redact_code = NULL WHERE id = '{contact}'")

    b.get('/jobs.xhtml')
    cookie = b.session()
    b.post('/jobs.xhtml', 'session', logout='')
    b.get('/jobs.xhtml')
    check('after logging out, pages need a login again', 'login:password' in b.text)
finally:
    sql(f"""UPDATE system.setting SET active = '{expiry_was}' WHERE name = 'pword-expiry-days';
        UPDATE application.application SET classification_code = NULL WHERE id = '{job}' AND classification_code IS NOT NULL;
        UPDATE application.application SET {assignee} WHERE id = '{job}' AND assignee_id = 'zt_view';
        UPDATE party.party SET redact_code = NULL WHERE id = '{contact}' AND redact_code IS NOT NULL""")
    clean()
finish()

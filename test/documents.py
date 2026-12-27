#!/usr/bin/env python3
"""Tests adding, opening, classifying and removing documents on a job, against a running trial with DEMO data. Everything it creates is removed.
Usage: documents.py <base url> <command that runs psql on the trial database>"""
from trial import *

MARK = 'zd test ' + secrets.token_hex(4)
PDF = b'%PDF-1.4\n' + secrets.token_bytes(3000)
PNG = b'\x89PNG\r\n\x1a\n' + secrets.token_bytes(500)
TIF = b'II*\x00' + secrets.token_bytes(500)
make_users({'zd_all': ('true', None), 'zd_view': ('true', ['ApplnView']), 'zd_edit': ('true', ['ApplnView', 'ApplnEdit']),
            'zd_docs': ('true', ['ApplnView', 'ApplnEdit', 'SourceSave']), 'zd_none': ('true', []),
            'zd_restricted': ('true', ['ApplnView', 'ApplnEdit', 'SourceSave', 'ChangeSecClass', '02SEC_Restricted'])})


def documents(columns='count(*)', where='true'):
    return sql(f"SELECT {columns} FROM source.source s LEFT JOIN document.document d ON d.id = s.ext_archive_id WHERE s.reference_nr LIKE '{MARK}%' AND {where}")


def add(user, name=None, contents=None, **fields):
    user.get(f'/document-add.xhtml?id={job}')
    values = dict(type_input='notice', date_input='24/12/2026', reference=MARK) | fields
    return user.submit(f'/document-add.xhtml?id={job}', 'document', 'save', files={'file': (name or '', contents or b'')}, **values)


def link(source, of=None):
    return f'/document?job={of or job}&source={source}'


try:
    all_ = Browser().login('zd_all')
    task = sql("SELECT code FROM application.request_type WHERE status = 'c' ORDER BY code LIMIT 1")
    contact = dict(name='Zed', lastName='Documents', address='1 Test Street', gender_input='female')
    job, other = [all_.get('/job-edit.xhtml').submit('/job-edit.xhtml', 'job', 'save', description=MARK, task_input=task, **contact).url.split('id=')[1] for _ in range(2)]

    docs = Browser().login('zd_docs')
    check('a user who may add documents gets the link', 'id="addDocument"' in docs.get(f'/job.xhtml?id={job}').text)
    add(docs, 'notice.pdf', PDF, description='First <i>notice</i>')
    check('a PDF is added and shown on the job', docs.url.endswith(f'/job.xhtml?id={job}') and MARK in docs.text and 'Notice' in docs.text and '24 Dec 2026' in docs.text, docs.url)
    check('typed text is shown as text', '&lt;i&gt;notice' in docs.raw)
    first = documents('s.id')
    check('it has a number, its type and its name', documents("s.la_nr <> '' AND d.nr ~ '^[0-9]{8}$' AND d.extension = 'pdf' AND d.mime_type = 'application/pdf' AND d.description = 'notice.pdf' AND d.change_user = 'zd_docs'") == 't')
    docs.get(link(first))
    check('it opens in the browser, exactly as it was sent', docs.bytes == PDF and docs.headers['Content-Type'].startswith('application/pdf') and docs.headers['Content-Disposition'].startswith('inline'))
    check('the browser may not keep it or guess its type', docs.headers['Cache-Control'] == 'no-store' and docs.headers['X-Content-Type-Options'] == 'nosniff')
    add(docs, 'scan.jpg', PNG)
    check('a picture with the wrong ending is stored as what it is', documents('d.extension', "d.description = 'scan.jpg'") == 'png')
    add(docs, 'map.tif', TIF)
    check('a TIF is downloaded, as browsers cannot show it', docs.get(link(documents('s.id', "d.extension = 'tif'"))).headers['Content-Disposition'].startswith('attachment') and docs.bytes == TIF)
    add(docs, None, None, reference=MARK + ' paper')
    check('a document can be recorded without a file', documents('count(*)', 's.ext_archive_id IS NULL') == '1' and docs.get(link(documents('s.id', 's.ext_archive_id IS NULL'))).status == 404)

    count = documents()
    add(docs, 'notice.pdf', b'<html><script>alert(1)</script></html>')
    check('a web page named .pdf is refused', 'Only PDF, PNG, JPG and TIF' in docs.text and documents() == count)
    add(docs, 'big.pdf', b'%PDF-' + bytes(10_001 * 1024))
    check('a file above the setting max-file-size is refused with a message', 'The file is too large' in docs.text and documents() == count, docs.status)
    add(docs, 'notice.pdf', PDF, type_input='')
    check('the type is needed', 'Select document type' in docs.text and documents() == count)
    add(docs, 'notice.pdf', PDF, date_input='')
    check('the date is needed', docs.url.split('?')[0].endswith('/document-add.xhtml') and 'ui-messages-error' in docs.text and documents() == count)
    check('refused files are not left behind', sql("SELECT count(*) FROM document.document d WHERE change_user LIKE 'zd%' AND NOT EXISTS (SELECT 1 FROM source.source s WHERE s.ext_archive_id = d.id)") == '0')

    # Who may do what
    view, edit = Browser().login('zd_view'), Browser().login('zd_edit')
    check('a viewer can open the file', view.get(link(first)).bytes == PDF)
    check('but not add documents', 'id="addDocument"' not in view.get(f'/job.xhtml?id={job}').text and view.get(f'/document-add.xhtml?id={job}').status == 403)
    check('nor can someone who may change jobs but not save documents', edit.get(f'/document-add.xhtml?id={job}').status == 403)
    check('without a login the file cannot be opened', 'login:password' in Browser().get(link(first)).text)
    check('nor without the role to see jobs', Browser().login('zd_none').get(link(first)).status == 403)
    check('a document cannot be opened through another job', view.get(link(first, other)).status == 404)

    # Secret documents
    check('a user without the role to classify is not offered it', 'document:classification' not in docs.get(f'/document-add.xhtml?id={job}').text)
    restricted = Browser().login('zd_restricted')
    restricted.get(f'/document-add.xhtml?id={job}')
    check('no level above the user\'s own is offered', '02SEC_Restricted' in restricted.raw and '04SEC_Secret' not in restricted.raw)
    add(all_, 'secret.pdf', PDF + b'secret', reference=MARK + ' hush', classification_input='04SEC_Secret')
    secret, secret_file = documents('s.id, s.ext_archive_id', "s.classification_code = '04SEC_Secret'").split('|')
    check('a secret document can be added, and opened by a cleared user', all_.get(link(secret)).bytes == PDF + b'secret')
    check('others do not see it on the job', MARK + ' hush' not in view.get(f'/job.xhtml?id={job}').text)
    check('nor open it by its address', view.get(link(secret)).status == 404)
    # Point an open document at the secret file: the storage code itself must refuse
    sql(f"UPDATE source.source SET ext_archive_id = '{secret_file}' WHERE id = '{first}'")
    check('nor reach the secret file through another document', view.get(link(first)).status == 404 and all_.get(link(first)).bytes == PDF + b'secret')
    sql(f"UPDATE source.source SET ext_archive_id = (SELECT id FROM document.document WHERE description = 'notice.pdf' AND change_user = 'zd_docs' LIMIT 1), redact_code = '02SEC_Restricted' WHERE id = '{first}'")
    view.get(f'/job.xhtml?id={job}')
    check('a protected document is listed as "Restricted", without a link', 'Restricted' in view.text and f'source={first}' not in view.text and 'First' not in view.text)
    row = next(r for r in re.findall(r'<tr[^>]*>.*?</tr>', docs.get(f'/job.xhtml?id={job}').raw, re.S) if '>Restricted<' in r)
    check('nor can it be taken off the job by someone who may not read it', 'Open' not in row and 'Remove' not in row)
    check('and its file cannot be opened', view.get(link(first)).status == 404 and all_.get(link(first)).bytes == PDF)
    add(docs, 'more.png', PNG, reference=MARK + ' later')
    check('adding a document leaves hidden and protected ones alone', documents('count(*)', f"s.id IN ('{secret}', '{first}') AND EXISTS (SELECT 1 FROM application.application_uses_source u WHERE u.source_id = s.id) AND (s.id = '{secret}' OR s.description = 'First <i>notice</i>')") == '2')
    sql(f"UPDATE source.source SET redact_code = NULL WHERE id = '{first}'")

    # Removing
    docs.get(f'/job.xhtml?id={job}')
    row = next(r for r in re.findall(r'<tr[^>]*>.*?</tr>', docs.raw, re.S) if first in r)
    docs.submit(f'/job.xhtml?id={job}', 'docs', re.search(r'name="docs:(documents:\d+:\w+)"', row).group(1))
    check('a document can be taken off the job', docs.status == 200 and f'source={first}' not in docs.text and sql(f"SELECT count(*) FROM application.application_uses_source WHERE source_id = '{first}'") == '0', docs.status)
    check('the document itself is kept', documents('count(*)', f"s.id = '{first}'") == '1' and docs.get(link(first)).status == 404)
    docs.get(f'/document-add.xhtml?id={job}')
    count = documents()
    sql(f"UPDATE application.application SET status_code = 'completed' WHERE id = '{job}'")
    docs.submit(f'/document-add.xhtml?id={job}', 'document', 'save', files={'file': ('late.pdf', PDF)}, type_input='notice', date_input='24/12/2026', reference=MARK)
    check('nothing can be added to a completed job', 'Only a lodged job can be changed' in docs.text and documents() == count)
    check('but its documents can still be opened', docs.get(link(documents('s.id', "d.description = 'more.png'"))).bytes == PNG)
finally:
    sql(f"""CREATE TEMP TABLE j AS SELECT id, contact_person_id p FROM application.application WHERE description = '{MARK}';
        CREATE TEMP TABLE a AS SELECT address_id id FROM party.party WHERE id IN (SELECT p FROM j) AND address_id IS NOT NULL;
        DELETE FROM source.source WHERE reference_nr LIKE '{MARK}%'; DELETE FROM document.document WHERE change_user LIKE 'zd\\_%';
        DELETE FROM document.document_historic WHERE change_user LIKE 'zd\\_%'; DELETE FROM application.service WHERE application_id IN (SELECT id FROM j);
        DELETE FROM application.application WHERE id IN (SELECT id FROM j); DELETE FROM party.party WHERE id IN (SELECT p FROM j);
        DELETE FROM address.address WHERE id IN (SELECT id FROM a)""")
    clean()
finish()

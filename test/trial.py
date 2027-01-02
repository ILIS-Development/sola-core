"""Shared by the tests of a running trial: a small browser, SQL and throwaway users (names start with zt_, zj_, zd_, zw_, zn_, zm_, zi_, zo_, zp_, zl_ or zv_, so that the tests can run at once)."""
import hashlib, http.cookiejar, re, html.parser, secrets, shlex, subprocess, sys, urllib.error, urllib.parse, urllib.request
from html import unescape

BASE, PSQL = sys.argv[1].rstrip('/'), shlex.split(sys.argv[2])
PW = secrets.token_urlsafe(12)
OLD = hashlib.sha256(PW.encode()).hexdigest()
PREFIX = {'create_job.py': 'zj', 'documents.py': 'zd', 'workflow.py': 'zw', 'notices.py': 'zn', 'sending.py': 'zm', 'asking.py': 'zi', 'objections.py': 'zo', 'displays.py': 'zp', 'letters.py': 'zl', 'valuations.py': 'zv'}.get(sys.argv[0].split('/')[-1], 'zt')
results = []


psql = None


def sql(text):
    """Uses one psql for the whole test, as starting it anew for each question took most of the time."""
    global psql
    if psql is None:
        psql = subprocess.Popen(PSQL + ['-qAt', '-v', 'ON_ERROR_STOP=1'], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
        # The same time zone as the application, or "today" differs for part of the day
        psql.stdin.write("SELECT set_config('TimeZone', vl, false) FROM system.setting WHERE name = 'time-zone' AND active \\g /dev/null\n")
    end, lines = 'end ' + secrets.token_hex(8), []
    psql.stdin.write(text.rstrip().rstrip(';') + f';\n\\echo {end}\n')
    psql.stdin.flush()
    for line in psql.stdout:
        if line.rstrip('\n') == end:
            return ''.join(lines).strip()
        lines.append(line)
    psql = None  # it stops at an error; a next question, such as cleaning up, gets a new one
    print('SQL failed: ' + ''.join(lines), flush=True)  # here, as an error while cleaning up would hide it
    raise SystemExit(1)


def check(name, ok, detail=''):
    results.append(bool(ok))
    print(('PASS  ' if ok else 'FAIL  ') + name + (f'  [{detail}]' if detail and not ok else ''))


class Inputs(html.parser.HTMLParser):
    def __init__(self, page):
        super().__init__()
        self.values, self.open_name = {}, None
        self.feed(page)

    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        if tag == 'input' and a.get('name') and a.get('type') not in ('submit', 'button', 'checkbox', 'radio', 'file'):
            self.values[a['name']] = a.get('value') or ''
        elif tag in ('textarea', 'select'):
            self.open_name = a.get('name')
            self.values[self.open_name] = ''
        elif tag == 'option' and 'selected' in a and self.open_name:
            self.values[self.open_name] = a.get('value') or ''

    def handle_endtag(self, tag):
        if tag in ('textarea', 'select'):
            self.open_name = None

    def handle_data(self, data):
        if self.open_name and self.lasttag == 'textarea':
            self.values[self.open_name] += data


class Browser:
    def __init__(self):
        self.jar = http.cookiejar.CookieJar()
        self.open_ = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar)).open

    def get(self, path, data=None, files=None):
        headers = {}
        if files:
            mark = secrets.token_hex(16)
            headers['Content-Type'] = 'multipart/form-data; boundary=' + mark
            body = b''.join(f'--{mark}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n'.encode() for k, v in data.items())
            for field, (name, contents) in files.items():
                body += f'--{mark}\r\nContent-Disposition: form-data; name="{field}"; filename="{name}"\r\nContent-Type: application/octet-stream\r\n\r\n'.encode() + contents + b'\r\n'
            data = body + f'--{mark}--\r\n'.encode()
        elif data:
            data = urllib.parse.urlencode(data, doseq=True).encode()  # a list is several ticked boxes
        try:
            r = self.open_(urllib.request.Request(BASE + path, data, headers), timeout=30)
        except urllib.error.HTTPError as e:
            r = e
        self.status, self.url, self.headers, self.bytes = r.status, r.url, r.headers, r.read()
        self.raw = self.bytes.decode(errors='replace')
        self.text = unescape(self.raw)
        return self

    def post(self, path, form, files=None, **fields):
        state = re.search(r'name="jakarta.faces.ViewState"[^>]*value="([^"]*)"', self.text).group(1)
        nonce = re.search(r'nonce="([^"]+)"', self.text)  # PrimeFaces' script sends this back in a real browser
        data = {form: form, 'jakarta.faces.ViewState': state, 'primefaces.nonce': nonce.group(1) if nonce else ''} | {f'{form}:{k}': v for k, v in fields.items()}
        return self.get(path, data, files and {f'{form}:{k}': v for k, v in files.items()})

    def submit(self, path, form, button, files=None, **changes):
        """Sends every field on the page, as a real browser does, with the given changes."""
        fields = {k.split(':', 1)[1]: v for k, v in Inputs(self.raw).values.items() if k.startswith(form + ':')}
        return self.post(path, form, files, **(fields | changes | {button: ''}))

    def session(self):
        return next((c.value for c in self.jar if c.name == 'JSESSIONID'), None)

    def login(self, user, password=PW):
        self.get('/login.xhtml').post('/login.xhtml', 'login', user=user, password=password, go='')
        return self

    @property
    def inside(self):
        return self.url.endswith('/jobs.xhtml') and 'id="who"' in self.text

    @property
    def refused(self):
        return self.status == 200 and self.url.endswith('/login.xhtml') and 'is not right' in self.text and not Browser.get(self, '/jobs.xhtml').inside

    def find(self, **fields):
        self.get('/jobs.xhtml').post('/jobs.xhtml', 'search', find='', **fields)
        return self


def clean():
    like = f"LIKE '{PREFIX}\\_%'"
    sql(f"""DELETE FROM system.login_attempt WHERE username {like}; DELETE FROM system.appuser_appgroup WHERE appuser_id {like};
        DELETE FROM system.approle_appgroup WHERE appgroup_id {like}; DELETE FROM system.appuser WHERE id {like};
        DELETE FROM system.appuser_historic WHERE id {like}; DELETE FROM system.appgroup WHERE id {like};""")


def make_users(users):
    """users: name -> (active, roles); roles None means all of them."""
    clean()
    for name, (active, roles) in users.items():
        pick = 'code FROM system.approle' + ('' if roles is None else " WHERE code = ANY('{%s}')" % ','.join(roles))
        sql(f"""INSERT INTO system.appuser (id, username, first_name, last_name, passwd, active) VALUES ('{name}', '{name}', 'Test', '{name}', '{OLD}', {active});
            INSERT INTO system.appgroup (id, name) VALUES ('{name}', '{name}'); INSERT INTO system.appuser_appgroup (appuser_id, appgroup_id) VALUES ('{name}', '{name}');
            INSERT INTO system.approle_appgroup (approle_code, appgroup_id) SELECT code, '{name}' FROM (SELECT {pick}) r;""")


def finish():
    clean()
    print(f'{sum(results)} of {len(results)} passed')
    sys.exit(0 if results and all(results) else 1)

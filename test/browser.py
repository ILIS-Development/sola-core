"""Real-browser check (Chrome) of login, job search, opening a job and logging out.
If the job has notification, objection, public display and valuation tasks that are not started yet, those are tried too, which leaves records on the job: use a throwaway one.
Usage: SOLA_TEST_PASSWORD=... browser.py <base url> <user> <job number> <folder for screenshots> [name of a process with a usual period of 30 days]"""
import base64,json,os,socket,struct,subprocess,sys,tempfile,time,urllib.request
class CDP:
    def __init__(s,url):
        h,p=url[5:].split('/',1); ho,po=h.split(':'); s.k=socket.create_connection((ho,int(po)),10); s.k.settimeout(20)
        s.k.sendall(f'GET /{p} HTTP/1.1\r\nHost: {h}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: {base64.b64encode(os.urandom(16)).decode()}\r\nSec-WebSocket-Version: 13\r\n\r\n'.encode())
        s.f=s.k.makefile('rb'); 
        while s.f.readline().strip(): pass
        s.n=0; s.errs=[]
    def cmd(s,m,**p):
        s.n+=1; d=json.dumps({'id':s.n,'method':m,'params':p}).encode(); k=os.urandom(4); L=len(d)
        hd=b'\x81'+(bytes([128|L]) if L<126 else bytes([254])+struct.pack('>H',L) if L<65536 else bytes([255])+struct.pack('>Q',L)); s.k.sendall(hd+k+bytes(b^k[i%4] for i,b in enumerate(d)))
        while 1:
            data=b''; fin=0
            while not fin:
                a,b=s.f.read(2); fin=a&128; L=b&127
                if L==126: L=struct.unpack('>H',s.f.read(2))[0]
                elif L==127: L=struct.unpack('>Q',s.f.read(8))[0]
                data+=s.f.read(L)
            j=json.loads(data)
            if j.get('method') in('Runtime.exceptionThrown',): s.errs.append(json.dumps(j['params'])[:300])
            if j.get('id')==s.n: return j.get('result',j)
    def js(s,e):
        r=s.cmd('Runtime.evaluate',expression=e,awaitPromise=True,returnByValue=True); assert 'exceptionDetails' not in r,json.dumps(r)[:400]; return r['result'].get('value')
    def move(s,x,y): s.cmd('Input.dispatchMouseEvent',type='mouseMoved',x=x,y=y); time.sleep(.06)
    def click(s,x,y,n=1):
        s.move(x,y)
        for i in range(1,n+1):
            for t in('mousePressed','mouseReleased'): s.cmd('Input.dispatchMouseEvent',type=t,x=x,y=y,button='left',clickCount=i)
        time.sleep(.35 if n==1 else .5)

base,user,nr,shots,process=(sys.argv[1:]+[''])[:5]; pw=os.environ['SOLA_TEST_PASSWORD']; port=9334
ch=subprocess.Popen(['/Applications/Google Chrome.app/Contents/MacOS/Google Chrome','--headless=new',f'--remote-debugging-port={port}',f'--user-data-dir={tempfile.mkdtemp()}','--window-size=1300,900','--no-first-run','--disable-extensions','about:blank'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
R=[]
def t(n,ok,info=''): R.append(bool(ok)); print('PASS' if ok else 'FAIL',n,'' if ok else info)
try:
    for _ in range(100):
        try: T=json.load(urllib.request.urlopen(f'http://127.0.0.1:{port}/json',timeout=2)); break
        except Exception: time.sleep(.25)
    first=[x for x in T if x['type']=='page'][0]['webSocketDebuggerUrl']; me=first.split('/')[-1]; c=CDP(first); c.cmd('Runtime.enable'); c.cmd('Page.enable')
    c.cmd('Page.addScriptToEvaluateOnNewDocument',source="window.blocked=[];document.addEventListener('securitypolicyviolation',e=>blocked.push(e.violatedDirective+' '+e.blockedURI+' '+e.sample))")
    def wait(e,s=15):
        end=time.time()+s
        while time.time()<end:
            try:
                if c.js(e): return True
            except AssertionError: pass
            time.sleep(.15)
        return False
    el=lambda i:f"document.getElementById('{i}')"
    def click(i):
        x,y=c.js(f"(()=>{{const e={el(i)};e.scrollIntoView({{block:'center'}});const r=e.getBoundingClientRect();return [r.left+r.width/2,r.top+r.height/2]}})()"); c.click(x,y)
    def type_(i,v): click(i); c.js(f"{el(i)}.select()"); c.cmd('Input.insertText',text=v)
    def shot(n): open(f'{shots}/{n}.png','wb').write(base64.b64decode(c.cmd('Page.captureScreenshot',format='png')['data']))
    bad=[]
    c.cmd('Page.navigate',url=base+'/'); t('the address leads to the login page',wait(el('login:go')+'!=null')); shot('1-login'); bad+=c.js('blocked')
    type_('login:user',user); type_('login:password','wrong'); click('login:go'); t('wrong password: message shown',wait("document.body.innerText.includes('is not right')"),c.js('document.body.innerText')); bad+=c.js('blocked')
    type_('login:user',user); type_('login:password',pw); t0=time.time(); click('login:go'); t('login opens the jobs page',wait(el('search:find')+'!=null'),c.js('document.body.innerText')); print('     login took %.1f s'%(time.time()-t0)); shot('2-jobs')
    type_('search:nr',nr); t0=time.time(); click('search:find'); link=f"[...document.querySelectorAll('#search a')].find(a=>a.textContent.trim()==={json.dumps(nr)})"
    t('search lists the job without reloading the page',wait(link+'!=null'),c.js("document.getElementById('search').innerText")); print('     search took %.1f s'%(time.time()-t0)); shot('3-found'); bad+=c.js('blocked')
    c.js(link+'.click()'); t('the job opens',wait("location.pathname.endsWith('/job.xhtml')&&document.querySelector('h1').textContent.includes(%s)"%json.dumps(nr))); shot('4-job'); bad+=c.js('blocked')
    # Change the job: the page must work with its menus, buttons and script protection. Not saved, so the trial data stays as it is.
    t('the job can be opened for changes',c.js("document.getElementById('edit')!=null")); c.js("document.getElementById('edit').click()"); t('the change page opens',wait(el('job:save')+'!=null'))
    c.js("document.getElementById('job:task').scrollIntoView({block:'center'})"); before=c.js("document.querySelectorAll('[id=\"job:tasks\"] tbody tr').length")
    click('job:task'); time.sleep(.6); item="[...document.querySelectorAll('[id=\"job:task_panel\"] li')].filter(e=>e.offsetParent)[1]"; t('the task menu opens',wait(item+'!=null')); shot('5-menu')
    x,y=c.js(f"(()=>{{const r={item}.getBoundingClientRect();return [r.left+20,r.top+r.height/2]}})()"); c.click(x,y); click('job:addTask')
    t('a chosen task is added to the list',wait(f"document.querySelectorAll('[id=\"job:tasks\"] tbody tr').length=={before}+1")); type_('job:email','not an address'); click('job:save')
    t('a mistake is explained on the page',wait("document.body.innerText.includes('Invalid email format')"),c.js('document.body.innerText')[:300]); time.sleep(.5); t('and is in view beside the Save button',c.js("(()=>{const r=document.querySelector('[id=\"job:messages\"] li').getBoundingClientRect();return r.top>=0&&r.bottom<=innerHeight})()")); shot('6-edit'); bad+=c.js('blocked')
    # Attach a small PDF, open it, and take it off again
    back=c.js("location.search"); c.cmd('Page.navigate',url=base+'/document-add.xhtml'+back); t('the add document page opens',wait(el('document:file')+'!=null'))
    t('every box is directly under its label',c.js("[...document.querySelectorAll('.fields label')].filter(l=>l.offsetParent).every(l=>{const f=l.nextElementSibling;if(!f)return false;const a=l.getBoundingClientRect(),b=f.getBoundingClientRect();return Math.abs(a.left-b.left)<3&&b.top>=a.bottom-3&&b.width>0})"))
    pdf=b"%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 200]>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF\n"
    path=os.path.join(tempfile.mkdtemp(),'browser-test.pdf'); open(path,'wb').write(pdf); ref='browser test '+str(int(time.time()))
    click('document:type'); time.sleep(.6); item="[...document.querySelectorAll('[id=\"document:type_panel\"] li')].filter(e=>e.offsetParent)[1]"; wait(item+'!=null')
    x,y=c.js(f"(()=>{{const r={item}.getBoundingClientRect();return [r.left+20,r.top+r.height/2]}})()"); c.click(x,y)
    type_('document:reference',ref); type_('document:date_input','24/12/2026'); c.cmd('Input.dispatchKeyEvent',type='keyDown',key='Tab',code='Tab',windowsVirtualKeyCode=9); time.sleep(.4)
    t('the calendar does not cover the form after a date is typed',c.js("[...document.querySelectorAll('.p-datepicker-panel')].every(e=>!e.offsetParent)"))
    root=c.cmd('DOM.getDocument')['root']['nodeId']; node=c.cmd('DOM.querySelector',nodeId=root,selector='[id="document:file"]')['nodeId']; c.cmd('DOM.setFileInputFiles',files=[path],nodeId=node); shot('7-add-document')
    bad+=c.js('blocked'); click('document:save'); rowjs=f"[...document.querySelectorAll('[id=\"docs:documents\"] tbody tr')].find(r=>r.textContent.includes({json.dumps(ref)}))"
    t('a chosen file is saved and listed',wait("location.pathname.endsWith('/job.xhtml')&&"+rowjs+'!=null'),c.js('document.body.innerText')[:300]); c.js(rowjs+".scrollIntoView({block:'center'})"); shot('8-documents')
    t('the link gives back the same file',c.js(f"fetch({rowjs}.querySelector('a').href).then(r=>r.text())")==pdf.decode())
    c.js("window.asked=0;window.confirm=()=>{asked++;return false}"); c.js(rowjs+".querySelector('button').click()"); time.sleep(1.2)
    t('Remove asks first, and "Cancel" keeps the document',c.js('window.asked')==1 and c.js(rowjs+'!=null')); c.js("window.confirm=()=>true"); c.js(rowjs+".querySelector('button').click()"); time.sleep(.5)
    t('"OK" takes it off the job',wait("document.querySelector('[id=\"docs:documents\"]')!=null&&window.asked===undefined&&"+rowjs+'==null')); bad+=c.js('blocked')
    # The tasks: start, find people, search for a person, record an objection and its timeline
    task=lambda name:f"[...document.querySelectorAll('[id=\"tasks:services\"] tbody tr')].find(r=>r.textContent.includes({json.dumps(name)}))"
    button=lambda r,label:f"[...({r}).querySelectorAll('button')].find(b=>b.textContent.trim()==={json.dumps(label)})"
    labels_ok="[...document.querySelectorAll('.fields label')].filter(l=>l.offsetParent&&!l.closest('.ticks')).every(l=>{const f=l.nextElementSibling;if(!f)return false;const a=l.getBoundingClientRect(),b=f.getBoundingClientRect();return Math.abs(a.left-b.left)<3&&b.top>=a.bottom-3&&b.width>0})"
    if c.js(f"{task('Notifications')}!=null&&{button(task('Notifications'),'Start')}!=null"):
        job=c.js('location.href'); shot('9-tasks'); c.js(button(task('Notifications'),'Start')+'.click()'); t('Start opens the people to notify',wait(el('notify:find')+'!=null'),c.js('document.body.innerText')[:300]); bad+=c.js('blocked')
        click('notify:find'); t('the people on the properties are listed',wait("document.body.innerText.includes('added.')&&document.querySelectorAll('[id=\"notify:people\"] tbody tr').length>0"),c.js('document.body.innerText')[:300]); shot('10-people'); bad+=c.js('blocked')
        # Serving notices: the period, everyone on the page at once, then one person's entries
        menu=lambda i,text:(click(i),time.sleep(.6),c.js(f"(()=>{{const e=[...document.querySelectorAll('[id=\"{i}_panel\"] li')].find(e=>e.offsetParent&&e.textContent.trim()==={json.dumps(text)});if(!e)return null;e.scrollIntoView({{block:'nearest'}});const r=e.getBoundingClientRect();return [r.left+20,r.top+r.height/2]}})()"))[2]
        def choose(i,text): at=menu(i,text); assert at,(i,text); c.click(*at); time.sleep(.5)
        t('every box on the list page is directly under its label',c.js(labels_ok)); bad+=c.js('blocked')
        if process: choose('period:process',process); t('choosing a process fills in its usual length',wait(el('period:length')+".value=='30'"),c.js(el('period:length')+'.value')); bad+=c.js('blocked')
        else: type_('period:length','30')
        type_('period:start_input','01/12/2026'); c.cmd('Input.dispatchKeyEvent',type='keyDown',key='Tab',code='Tab',windowsVirtualKeyCode=9); time.sleep(.4); shot('10a-period'); click('period:save')
        t('the closing date is worked out',wait("document.body.innerText.includes('up to and including 31 Dec 2026')"),c.js('document.body.innerText')[:400]); bad+=c.js('blocked')
        click('notify:tickAll'); t('everyone on the page can be ticked',c.js("[...document.querySelectorAll('[id=\"notify:people\"] input[type=checkbox]')].every(e=>e.checked)"))
        choose('notify:means','Post'); type_('notify:date_input','01/12/2026'); c.cmd('Input.dispatchKeyEvent',type='keyDown',key='Tab',code='Tab',windowsVirtualKeyCode=9); time.sleep(.4); click('notify:record')
        t('which address was used has to be chosen',wait("document.body.innerText.includes('Choose which address or number was used')")); t('the date and ticks are kept',c.js(el('notify:date_input')+".value=='01/12/2026'&&[...document.querySelectorAll('[id=\"notify:people\"] input[type=checkbox]')].every(e=>e.checked)"))
        choose('notify:contact','Address'); shot('10b-record'); click('notify:record'); t('missing addresses are reported',wait("document.body.innerText.includes('the address is not in their record')"),c.js('document.body.innerText')[:300]); t('the date chosen is saved',c.js("document.getElementById('notify:people').textContent.includes('1 Dec 2026')")); t('service is recorded for all of them',wait("document.body.innerText.includes('Service recorded for')&&!document.getElementById('notify:people').textContent.includes('Not yet')"),c.js('document.body.innerText')[:300]); shot('10c-recorded'); bad+=c.js('blocked')
        back2=c.js('location.href'); c.js("document.querySelector('[id=\"notify:people\"] tbody a').click()"); t('one person opens, with the entry',wait("document.getElementById('service:attempts')!=null&&document.getElementById('service:attempts').textContent.includes('Post')"))
        t('every box about service is directly under its label',c.js(labels_ok)); choose('service:means','By hand'); choose('service:result','Served'); type_('service:servedBy','Browser test'); shot('10d-attempt'); click('service:save')
        t('a second attempt is added',wait("document.getElementById('service:attempts')!=null&&document.getElementById('service:attempts').textContent.includes('Browser test')&&document.getElementById('service:attempts').textContent.includes('Post')")); c.js("document.getElementById('service').scrollIntoView()"); shot('10e-attempts'); bad+=c.js('blocked')
        c.cmd('Page.navigate',url=back2); wait(el('notify:add')+'!=null')
        c.cmd('Page.navigate',url=base+'/settings.xhtml'); wait(el('settings:emailOn')+'!=null'); choose('settings:emailOn','Yes'); click('settings:saveEmail'); t('sending emails can be switched on',wait("document.body.innerText.includes('Sending emails is switched on')"),c.js('document.body.innerText')[:300]); shot('10f-settings'); t('every box in the settings is directly under its label',c.js(labels_ok)); c.js(el('account:host')+".scrollIntoView()"); shot('10f-account'); bad+=c.js('blocked')
        c.cmd('Page.navigate',url=back2); t('sending an email is offered',wait(el('notify:send')+'!=null')); click('notify:tickAll'); type_('notify:subject','Notice for job #{job}'); type_('notify:message','Dear #{name}'); c.js(el('notify:subject')+'.scrollIntoView()'); shot('10g-email')
        t('every box for the email is directly under its label',c.js(labels_ok)); c.js("window.asked=0;window.confirm=()=>{asked++;return true}"); click('notify:send'); t('people without an address are named',wait("document.body.innerText.includes('no valid email address: ')"),c.js('document.body.innerText')[:300]); bad+=c.js('blocked')
        # Letters: the office first, then a check, a sample in a new window and the PDF on the job
        c.cmd('Page.navigate',url=base+'/office.xhtml'); wait(el('office:name')+'!=null'); t('every box for the office is directly under its label',c.js(labels_ok))
        if not c.js(el('office:name')+'.value'): type_('office:name','Trial Land Office')
        if not c.js(el('office:address')+'.value'): type_('office:address','PO Box 1\nHoniara')
        click('office:save'); t('the office is saved',wait("document.body.innerText.includes('New letters have these details')"),c.js('document.body.innerText')[:300]); shot('21-office'); bad+=c.js('blocked')
        c.cmd('Page.navigate',url=back2); wait(el('notify:heading')+'!=null'); c.js(el('notify:heading')+".value") or (choose('notify:letterTemplate','Notice with a closing date, as a letter'), click('notify:useLetter')); t('the starter letter is filled in',wait(el('notify:heading')+"?.value.includes('#{property}')"))
        choose('notify:everyone','Everyone on the list, on all pages'); choose('notify:withoutAddress','Write too, for delivery by hand'); t('every box for the letter is directly under its label',c.js(labels_ok)); c.js(el('notify:letterTemplate')+'.scrollIntoView()'); shot('22-letter')
        click('notify:checkLetters'); t('the check tells how many letters there would be',wait("document.body.innerText.includes('would be produced')"),c.js('document.body.innerText')[:400]); t('the choices are kept',c.js(el('notify:everyone_input')+".value=='true'&&"+el('notify:withoutAddress_input')+".value=='true'")); shot('23-check'); bad+=c.js('blocked')
        tabs=lambda:[x for x in json.load(urllib.request.urlopen(f'http://127.0.0.1:{port}/json',timeout=5)) if x['type']=='page']; n=len(tabs()); click('notify:sampleLetter'); end=time.time()+15
        while len(tabs())==n and time.time()<end: time.sleep(.3)
        t('the sample opens in a new window, and this page stays',len(tabs())==n+1 and c.js(el('notify:heading')+'!=null')); bad+=c.js('blocked')
        for x in tabs():
            if x['webSocketDebuggerUrl'].split('/')[-1]!=me: urllib.request.urlopen(f"http://127.0.0.1:{port}/json/close/{x['id']}",timeout=5)
        c.js("window.asked=0;window.confirm=()=>{asked++;return false}"); click('notify:produceLetters'); time.sleep(1); t('producing asks first',c.js('window.asked')==1 and c.js("!document.body.innerText.includes('in one PDF under Documents')"))
        c.js("window.confirm=()=>true"); click('notify:produceLetters'); t('the letters are produced',wait("document.body.innerText.includes('in one PDF under Documents')"),c.js('document.body.innerText')[:400]); shot('24-produced'); bad+=c.js('blocked')
        c.cmd('Page.navigate',url=job); t('they are on the job',wait("document.body.innerText.includes('to people to notify, produced by')")); c.js("[...document.querySelectorAll('h2')].find(e=>e.textContent=='Documents').scrollIntoView()"); shot('25-documents')
        c.cmd('Page.navigate',url=back2); wait(el('notify:add')+'!=null')
        c.js(el('notify:add')+'.click()'); t('the page for one person opens',wait(el('person:search')+'!=null')); t('every box is directly under its label',c.js(labels_ok))
        type_('person:search','an'); click('person:findPerson'); t('people are found without reloading the page',wait(el('person:partyId')+'!=null'),c.js('document.body.innerText')[:300]); shot('11-person'); bad+=c.js('blocked')
        # An organisation whose notices go to an office holder
        choose('person:organisation','Organisation'); type_('person:name','Browser Ministry'); type_('person:addressee','The Permanent Secretary'); click('person:save'); link="[...document.querySelectorAll('a')].find(a=>a.textContent=='Browser Ministry')"; t('an organisation is added',wait(link+'!=null'),c.js('document.body.innerText')[:300])
        c.js(link+'.click()'); t('its office holder is on its page',wait(el('person:usualAddressee')+"?.value=='The Permanent Secretary'")); t('every box on it is directly under its label',c.js(labels_ok)); type_('person:thisAddressee','Commissioner of Lands'); shot('26-office-holder'); bad+=c.js('blocked'); click('person:save')
        wait(link+'!=null'); c.js(link+'.click()'); t('one notice can go to someone else',wait(el('person:thisAddressee')+"?.value=='Commissioner of Lands'"))
        c.cmd('Page.navigate',url=job); wait(task('Objections')+'!=null'); c.js(button(task('Objections'),'Start')+'.click()'); t('Start opens the objections',wait(el('objections:add')+'!=null')); click('objections:add'); t('its button opens the form',wait(el('objection:nr')+'!=null'))
        t('a new objection starts empty',c.js("[...document.querySelectorAll('[id=objection] input:not([type=hidden]):not([type=checkbox]),[id=objection] textarea')].filter(e=>!e.value&&!/property|filter/.test(e.id+e.name)).length==5")); t('every box on the objection is directly under its label',c.js(labels_ok))
        type_('objection:nr','BT 1'); type_('objection:lodged_input',time.strftime('%d/%m/%Y')); type_('objection:description','Value too high'); c.js("document.getElementById('objection:about').scrollIntoView()"); t('its property can be chosen, and its owners appear',c.js("document.getElementById('objection:property_input').value")!='' or (c.js("(()=>{let i=document.getElementById('objection:property_input');window.pick=[...i.options].find(o=>o.value).text})()") or choose('objection:property',c.js('pick'))or True)and wait(el('objection:rightHolders')+'!=null')); shot('12-objection'); bad+=c.js('blocked'); click('objection:save')
        t('the objection is saved, with its property',wait(el('timeline:save')+'!=null')and c.js("document.getElementById('objection:property_input').value!=''"),c.js('document.body.innerText')[:300])
        type_('timeline:comment','Phoned the objector'); click('timeline:save'); t('an event is added to the timeline',wait("document.getElementById('timeline:list').textContent.includes('Phoned the objector')")); c.js("document.getElementById('timeline').scrollIntoView()"); shot('13-timeline'); bad+=c.js('blocked')
        # Asking for information: the objection's page and list, the job on hold and back, the list of all requests, and the code lists
        t('an objector is needed before asking',c.js("document.getElementById('infoRequests').textContent.includes('Add an objector first')"))
        c.js("[...document.querySelectorAll('[id=\"objection:rightHolders\"] button')][0].click()"); t('an owner becomes the objector, and their other properties are looked up',wait("document.body.innerText.includes('Other properties of the objector')"),c.js('document.body.innerText')[:400]); c.js("[...document.querySelectorAll('h2')].find(e=>e.textContent=='Objector').scrollIntoView()"); shot('13-others'); bad+=c.js('blocked')
        c.cmd('Page.navigate',url=job); wait("document.querySelector('#ask')!=null"); c.js("document.querySelector('#ask').click()"); t('the page to ask for information opens',wait(el('ask:save')+'!=null')); t('every box for the request is directly under its label',c.js(labels_ok)); shot('15-ask')
        choose('ask:type','Correction of documents'); choose('ask:means','Phone'); type_('ask:text','Sign page 2'); type_('ask:replyBy_input','31/12/2030'); c.cmd('Input.dispatchKeyEvent',type='keyDown',key='Tab',code='Tab',windowsVirtualKeyCode=9); time.sleep(.4); bad+=c.js('blocked'); c.js("window.asked=0;window.confirm=()=>{asked++;return true}"); click('ask:save')
        t('the job is on hold, with the request listed',wait("document.getElementById('infoRequests')!=null&&document.getElementById('infoRequests').textContent.includes('Waiting, ')"),c.js('document.body.innerText')[:400]); shot('16-hold'); bad+=c.js('blocked')
        c.cmd('Page.navigate',url=base+'/requests.xhtml'); t('it is in the list of all requests',wait("document.getElementById('waiting')!=null&&document.getElementById('waiting').textContent.includes('Correction of documents')")); shot('17-waiting')
        c.cmd('Page.navigate',url=job); wait("document.querySelector('[id=\"infoRequests:requests\"] tbody a')!=null"); c.js("document.querySelector('[id=\"infoRequests:requests\"] tbody a').click()"); t('the request opens',wait(el('request:answer')+'!=null')); t('every box on it is directly under its label',c.js(labels_ok)); type_('request:reply','Signed copy brought in'); shot('18-request'); click('request:answer')
        t('with the reply the job goes on',wait("document.body.innerText.includes('The reply is recorded')&&document.getElementById('infoRequests').textContent.includes('Answered')"),c.js('document.body.innerText')[:400]); bad+=c.js('blocked')
        c.cmd('Page.navigate',url=base+'/code-lists.xhtml?list=EMAIL_TEMPLATE'); wait(el('codes:message')+'!=null'); t('every box for a template is directly under its label',c.js(labels_ok)); shot('19-templates')
        c.cmd('Page.navigate',url=base+'/code-lists.xhtml?list=INFO_REQUEST'); wait(el('codes:name')+'!=null'); c.js("[...document.querySelectorAll('[id=\"codes:entries\"] button')][0].click()"); wait("document.body.innerText.includes('Change Correction')"); c.js("window.asked=0;window.confirm=()=>{asked++;return false}"); click('codes:save'); time.sleep(1); t('a protected entry asks first',c.js('window.asked')==1); shot('20-protected'); bad+=c.js('blocked')
        # Public display, if the job has that task
        c.cmd('Page.navigate',url=job); wait(task('Objections')+'!=null')
        if c.js(f"{task('Public Display')}!=null"):
            tab=lambda:(c.cmd('Input.dispatchKeyEvent',type='keyDown',key='Tab',code='Tab',windowsVirtualKeyCode=9),time.sleep(.4)); soon=time.strftime('%d/%m/%Y',time.localtime(time.time()+864000))
            c.js(button(task('Public Display'),'Start')+'.click()'); t('Start opens the public displays',wait(el('displays:add')+'!=null')); bad+=c.js('blocked'); click('displays:add'); t('its button opens the form',wait(el('display:place')+'!=null')); t('every box for a display is directly under its label',c.js(labels_ok))
            choose('display:type','Noticeboard or poster'); type_('display:place','Browser test office'); type_('display:from_input',time.strftime('%d/%m/%Y')); tab(); type_('display:to_input',soon); tab(); choose('display:status','Ready'); shot('21-display'); bad+=c.js('blocked'); click('display:save')
            t('the display is listed, on display now',wait("document.getElementById('displays:list')!=null&&/Browser test office.*On display now/s.test(document.getElementById('displays:list').textContent)"),c.js('document.body.innerText')[:400]); shot('22-displays'); bad+=c.js('blocked')
            c.js(button("document.querySelector('[id=\"displays:list\"] tbody tr')",'Start objections on this date')+'.click()'); t('its date is filled in for the objection period',wait("document.body.innerText.includes('Nothing is saved yet')&&"+el('period:start_input')+".value=="+json.dumps(time.strftime('%d/%m/%Y')))); shot('23-period'); bad+=c.js('blocked')
        # Valuations, if the job has that task
        c.cmd('Page.navigate',url=job); wait(task('Objections')+'!=null')
        if c.js(f"{task('Valuations')}!=null"):
            c.cmd('Page.navigate',url=base+'/document-add.xhtml'+job[job.index('?'):]); wait(el('document:file')+'!=null'); choose('document:type','Valuation'); type_('document:reference','browser report'); type_('document:date_input','24/12/2026'); tab()
            root=c.cmd('DOM.getDocument')['root']['nodeId']; node=c.cmd('DOM.querySelector',nodeId=root,selector='[id="document:file"]')['nodeId']; c.cmd('DOM.setFileInputFiles',files=[path],nodeId=node); click('document:save')
            wait("location.pathname.endsWith('/job.xhtml')&&"+task('Valuations')+'!=null'); c.js(button(task('Valuations'),'Start')+'.click()'); t('Start opens the valuations',wait(el('valuations:add')+'!=null')); bad+=c.js('blocked'); click('valuations:add')
            t('its button opens the form',wait(el('valuation:nr')+'!=null')); t('every box for a valuation is directly under its label',c.js(labels_ok))
            c.js("document.querySelector('[id=\"valuation:property\"]').scrollIntoView({block:'center'})"); click('valuation:property'); time.sleep(.6); item="[...document.querySelectorAll('[id=\"valuation:property_panel\"] li')].filter(e=>e.offsetParent)[1]"; wait(item+'!=null')
            x,y=c.js(f"(()=>{{const r={item}.getBoundingClientRect();return [r.left+20,r.top+r.height/2]}})()"); c.click(x,y); time.sleep(.5)
            type_('valuation:nr','BT V1'); type_('valuation:amount','310,000.50'); type_('valuation:date_input','01/11/2026'); tab(); choose('valuation:type','Market'); shot('24-valuation'); bad+=c.js('blocked'); click('valuation:save')
            t('without a document it is refused, and the amount stays filled in',wait("document.body.innerText.includes('Tick at least one document')") and c.js(el('valuation:amount')+'.value')=='310,000.50'); c.js("[...document.querySelectorAll('[id=\"valuation:documents\"] tr')].find(r=>r.textContent.includes('browser report')||r.textContent.includes('Valuation')).querySelector('input').click()"); click('valuation:save')
            t('the valuation is listed',wait("document.getElementById('valuations:list')!=null&&/BT V1.*310,000.50.*Market/s.test(document.getElementById('valuations:list').textContent)"),c.js('document.body.innerText')[:400]); shot('25-valuations'); bad+=c.js('blocked')
            c.js("document.querySelectorAll('[id=\"valuations:list\"] tbody a')[0].click()"); t('the valuation is confidential from the start',wait("document.getElementById('level')!=null&&document.getElementById('level').textContent=='Confidential'")); t('every box for its level is directly under its label',c.js(labels_ok))
            choose('levels:level','Restricted'); type_('levels:reason','Browser test'); c.js("window.confirm=()=>true"); click('levels:change'); t('the level is changed, with the reason',wait("document.getElementById('changes')!=null&&/Confidential.*Restricted.*Browser test/s.test(document.getElementById('changes').textContent)"),c.js('document.body.innerText')[:400]); c.js("document.getElementById('security').scrollIntoView()"); shot('27-level'); bad+=c.js('blocked'); click('all'); wait("document.getElementById('valuations:list')!=null")
            c.js("document.querySelectorAll('[id=\"valuations:list\"] tbody a')[1].click()"); t('the property opens, with all its valuations',wait("location.pathname.endsWith('/property-valuations.xhtml')&&document.getElementById('list').textContent.includes('BT V1')")); shot('26-property'); bad+=c.js('blocked')
        c.cmd('Page.navigate',url=job); wait(task('Objections')+'!=null'); c.js("window.asked=0;window.confirm=()=>{asked++;return false}"); c.js(button(task('Objections'),'Complete')+'.click()'); time.sleep(1); t('Complete asks first',c.js('window.asked')==1 and c.js(button(task('Objections'),'Complete')+'!=null'))
        c.js("window.confirm=()=>true"); c.js(button(task('Objections'),'Complete')+'.click()'); t('the task is completed',wait(button(task('Objections'),'Reopen')+'!=null')); t('with a warning, as the objection is not settled',c.js("document.body.innerText.includes('not settled yet: 1 of 1.')")); shot('14-warning'); bad+=c.js('blocked')
    click('session:logout'); t('logging out returns to the login page',wait(el('login:go')+'!=null'))
    t('nothing blocked by the script protection',not bad,bad[:3]); t('no page errors',not c.errs,c.errs[:2])
finally: ch.terminate(); ch.wait(10)
print(sum(R),'of',len(R),'passed'); sys.exit(not all(R))

# Actions that behave differently in Registry and State Land

Compared 2026-12-26 from the 1503a source, method by method, ignoring comments and spacing. Six server components were compared: application, administrative,
cadastre, transaction, source and party. Of the 153 actions in both applications, 135 are the same and 18 differ.

Rule: Registry's behaviour is the default. State Land's is kept beside it and chosen by a setting. Each needs a test of both behaviours before it is moved here.

**The setting:** `product-code` in `system.setting`, which both applications already have. `ssl` is State Land; anything else, or no setting, is Registry.
In the code: `SystemEJB.isStateLand()`. Settings are kept in memory, so restart after changing it by SQL.

**Moved so far, tested both ways** (`test/create_job.py`, `test/as_registry.sh`): `createApplication` and `saveApplication`, except Registry's emails.
If the email service is on, the server log warns that they are not sent.

## Real differences
| Subject | Actions | Registry | State Land |
|---|---|---|---|
| Emails to related people | Create and save application; approve, archive, cancel, despatch, lapse, requisition, withdraw; service complete, revert, cancel (12 actions) | Sends an email, if the email service is on (it is off as shipped) | No email |
| Fees and parcel checks | `createApplication`, `saveApplication` | Calculates fees; checks parcels | Neither. On creating, calculates completion dates only |
| Contact on a job | Desktop screens, before saving | Name, last name and address needed; gender too on a new job | Nothing needed (the check is switched off) |
| Assignment on lodging | `createApplication` | Not assigned by this action; sets the contact as a natural person | Assigned to the current user; contact not changed |
| Notations on approval | `approveTransaction` | Changes the status of the transaction's property notations | Does not |
| People to notify | `getNotifyParties` | Searches properties | Searches state land |
| State land transactions | `changeStatusOfTransactionObjectsOnApproval`, `validateTransaction` | Not known | Extra steps for changing and disposing of state land parcels |

**People to notify** is moved and tested both ways (`test/workflow.py`, `test/as_registry.sh`), as a new query in `WorkflowSqlProvider`. Properties changed by the
job's own tasks are chosen as in the table: state land for State Land, other property for Registry. Properties a user listed on the job are used whatever their type.

## Written differently, expected to have the same effect (to confirm by test)
`getService` (Registry also accepts an empty id) and `getAgents`.

## New in sola-core, for both applications
Neither application had these. All generic: the choices, lengths and time zone are set by each implementation on screen.

| Subject | What it does | Where |
|---|---|---|
| Serving notices | Each attempt at serving a notice on a person or company is recorded: date, means, address or number, by whom, result, proof, document. For one person or several at once. It records service; it does not send anything | `db/04-serving-notices.sql`, `test/notices.py` |
| Objection period | Set on a job, from the usual period of the process chosen (days or months) or by hand. Late objections are saved with a warning, then accepted or declined with a reason | The same |
| Code lists | Means of service, proof of service and objection periods by process, edited on screen with Web Admin's role `ManageRefdata`. Ordinary SOLA code list tables. Not kept in memory, so changes count at once | `CodeListEJB` |
| Time zone | Setting `time-zone`, on screen with Web Admin's role `ManageSettings`. SOLA itself follows the clock of the server | `LocalTimeEJB` |
| Email templates | Standard texts, chosen and changed by the user before sending. Edited with the code lists. A field that is unknown where the text is used is refused | `db/06-information-requests.sql`, `test/asking.py` |
| Asking for information or corrections | One person is asked, about a job or an objection, with a last day to reply. About a job it uses SOLA's own actions: requisition (on hold), resubmit, lapse. About an objection only that objection waits, with the new statuses "Waiting for information" and "Lapsed". The request and reply are on its timeline | `InfoRequestEJB`, the same |
| Lapsing | SOLA lets a user lapse a requisitioned job at any moment. Here the business rules for the target `info_request` decide: the last day has passed, and an email from the system did go out. Nothing lapses by itself. An implementation can change the rules or make them warnings | The same |
| Role `ApplnLapse` | The code of both applications asks for it, but neither database has it. Added, for the groups that may withdraw a job, as in Registry's desktop | The same |
| Protected code list entries | After SOLA's record security: a mark on the entry, and the role `ManageProtected` to change it or the mark. Shipped for objection periods, kinds of request, the means "Email" and the two statuses above. The database refuses a change by any other program. Given to groups that manage users and roles | The same |
| Property of an objection | State Land allows none or several. Here exactly one is needed, and the objector acts for all its owners. One recorded about several before keeps them until a user chooses. A second objection about a property gives a warning | `PropertyFinderEJB`, `db/07-objection-property.sql`, `test/objections.py` |
| A person's other properties | New, for objectors and people to notify: those under the same person record, and those under the same name, to be checked | The same |
| Public display: place, standing today, checks | State Land records the kind, reference, dates, status, comments and documents. New: the place or publication, how the display stands today (from its status and dates), and a check that it does not end before it starts. Two more kinds: noticeboard or poster, and radio. Completing the task with displays unfinished gives a warning: the business rule `display-all-finished` | `db/08-public-display.sql`, `test/displays.py` |
| Public display and the objection period | A display's first date can be filled in as the start of the job's objection period. Only a user does that, and saves it; nothing follows by itself | The same |
| Kinds of public display | Edited on screen with the other code lists | The same |
| Valuations | As in State Land: one property, reference, amount, date, type, description and documents, under the task Manage Valuations; the amount only for users cleared for confidential information. State Land insisted on a document but let the rest be empty (an empty reference then failed in the database). Here reference, amount, date and type are needed too, and the amount cannot be below zero. The valuer, or source of the valuation, is on screen and optional: State Land has it in the database only. As in State Land, the property is fixed once saved, and the value typed for a property on the job is separate | `ValuationEJB`, `db/12-valuations.sql`, `test/valuations.py` |
| Valuations of a property | State Land shows them on a tab of the property. There is no property page here yet, so they have a page of their own, opened from the job or from a valuation | The same |
| Who may see a valuation | State Land leaves the level to the user, and the valuation report open unless it is given one too. Here a new valuation and the documents ticked on it are Confidential from the start, so only users with that clearance can record one. Users with the role to change security levels can raise or lower it at any time, also after the job is closed: for the valuation, its amount and its documents together, with a reason. Who, when and why are kept. A document that serves another valuation stays as strict as that one. Valuations recorded earlier keep their level | `ValuationEJB`, `db/13-valuation-security.sql`, `test/valuations.py` |
| Types of valuation | Edited on screen with the other code lists | The same |
| Jobs with many properties | Above 50, properties are shown in pages with a search, and are searched for instead of listed when recording a person to notify or an objection. Task pages load the job without its properties | `TaskPage.LONG_LIST`, `ApplicationEJB.getJobWithoutProperties` |
| Reading the shared cache | Checked and read in two steps, so a page could fail while somebody saved a setting. Now read once | `CommonRepositoryImpl.getEntityList` |

These screens are here because the released Web Admin checks the old password hashes, which sola-core wipes at a user's first login (read from the code, not tried).

Two weaknesses in SOLA's shared code, seen here and avoided for the new lists only: a code list kept in memory is cleared just before a change is saved, so a page
opened at that moment can bring the old list back; and after a list is read in one language, a later request for the text in all languages gives that one language.

Document storage (`digitalarchive`) was compared 2026-12-27: no difference between the two applications.

Not compared yet: search, admin and system components, and business rules with the same name.

## Changed on purpose in sola-core, for both applications
| Subject | SOLA until now | sola-core |
|---|---|---|
| Stored passwords | Unsalted SHA-256 | Salted PBKDF2, replaced at each user's next login; old hashes are wiped, also from the history. The age of the password is kept, so expiry works as before. `system.setPassword` is replaced by `system.store_password` |
| Permission check when nobody is logged in | Allowed inside the code (`LocalInfo.isInRole`) | Refused |
| Database user of the application | Database owner | Limited user: can change records, not the structure |
| Protected contact or agent (`redact_code`) in job lists | Name hidden on the job, but shown in the lists | Shown as "Restricted" in the lists too, and cannot be found by searching for the name |
| Checks before a job is saved | Made only by the desktop screens | Made by the server: at least one task, a valid email address and phone number, Registry's contact rules |
| Changing a job that is no longer "lodged", or without the "edit" role | Prevented only by the desktop screens | Refused by the server |
| Phone numbers | Digits and spaces | A leading "+" is allowed too |
| Fees when a property or task is removed | Still counted until the next save | Not counted |
| File of a classified or protected document | Given to anyone with the role to view jobs or documents who had its id | Only to users cleared for every document record that uses the file, and opened through a job they may see |
| Taking a protected document off a job | Not checked by the server | Refused if the user may not read it |
| Kinds of file | PDF, PNG, JPG and TIF, judged by the file name | The same kinds, judged by the contents |
| Size of a file | No limit in the desktop applications | The setting `max-file-size` (10 MB as shipped), which SOLA had but did not use here |
| Shared scan folder | Files are picked from it | Not included: files are chosen in the browser |
| Finding people to notify | At most 100 properties; only if a task of the job has changed property or parcels; an owner of several properties is linked to the first only; right holders get the code `rightholder`, which does not exist (`rightHolder` does) | No limit; also from the properties listed on the job; linked to all their properties; right code |
| Saving people found | Opening the screen fills the list, "Save" keeps it | A button finds and saves them |
| Notification and objection tasks: started task, lodged and assigned job, a person's own comments, date of an objection | Checked only by the desktop screens, or not at all | Checked by the server |
| Same person twice on a notification list or an objection | Possible | Refused |
| Documents of a notification or objection | Any document can be added there | Chosen from the documents of the job |
| Searching for people | Protected names can be found | Left out, unless the user is cleared to read them |
| Repeated wrong passwords | No limit | After 5 in 15 minutes the user name has to wait |
| Emails that cannot be sent | Given up after five attempts and deleted, also while the mail server is down; an administrator may get an email | While the mail server cannot be reached they wait, without counting. A refused address is given up at once. The result is shown with the notice; no email to an administrator |
| Mail account | Set up in the application server, with the password readable in its configuration | On the Settings screen, with the password encrypted and never shown again. The setting `email-mailer-jndi-name` is not used |
| Letters | State Land has a few with fixed wording (lease offer, lease refusal); none for people to notify | Letters to people to notify, as one PDF kept with the job's documents; the wording is edited on screen. Protected people are left out, as everyone who can see the job can open the PDF |
| Agency that holds state land | "State Landholder" on the property, but "Owner" in the notification task | State Landholder in both. Other land still has an owner |
| Notices to an organisation | To its name only | Can be addressed to an office holder, such as The Permanent Secretary. The title is kept with the organisation (`party.party.addressee`) and can differ for one notice. The owner stays the organisation |
| Changing the record of someone who holds a right in land | Meant to need the role `RHSave`, but the server never recognised a right holder, so the rule was never applied (both applications) | The rule works. Saving a job without changing its contact does not need the role |
| Emails sent together | In one transaction, so a fault in one could send others again | Each in its own |
| Business rules that are not met but do not stop a task | Shown by the desktop screens | Shown in the web pages too |
| Completing the objections task with objections unsettled | Nothing said | Allowed, with a warning: the business rule `objections-all-settled` |

Worth knowing: fee rates are stored to two decimals, in both applications, so the smallest fee based on value is 1% of the value.

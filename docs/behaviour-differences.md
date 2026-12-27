# Actions that behave differently in Registry and State Land

Compared 2026-12-26 from the 1503a source, method by method, ignoring comments and spacing. Six server components were compared: application, administrative,
cadastre, transaction, source and party. Of the 153 actions in both applications, 135 are the same and 18 differ.

Rule: Registry's behaviour is the default. State Land's is kept beside it and chosen by a setting. Each needs a test of both behaviours before it is moved here.

## Real differences
| Subject | Actions | Registry | State Land |
|---|---|---|---|
| Emails to related people | Create and save application; approve, archive, cancel, despatch, lapse, requisition, withdraw; service complete, revert, cancel (12 actions) | Sends an email, if the email service is on (it is off as shipped) | No email |
| Fees and parcel checks | `createApplication`, `saveApplication` | Calculates fees; checks parcels | Neither. On creating, calculates completion dates only |
| Assignment on lodging | `createApplication` | Not assigned by this action; sets the contact as a natural person | Assigned to the current user; contact not changed |
| Notations on approval | `approveTransaction` | Changes the status of the transaction's property notations | Does not |
| People to notify | `getNotifyParties` | Searches properties | Searches state land |
| State land transactions | `changeStatusOfTransactionObjectsOnApproval`, `validateTransaction` | Not known | Extra steps for changing and disposing of state land parcels |

## Written differently, expected to have the same effect (to confirm by test)
`getService` (Registry also accepts an empty id) and `getAgents`.

Not compared yet: search, admin and system components, and business rules with the same name.

## Changed on purpose in sola-core, for both applications
| Subject | SOLA until now | sola-core |
|---|---|---|
| Stored passwords | Unsalted SHA-256 | Salted PBKDF2, replaced at each user's next login; old hashes are wiped, also from the history. The age of the password is kept, so expiry works as before. `system.setPassword` is replaced by `system.store_password` |
| Permission check when nobody is logged in | Allowed inside the code (`LocalInfo.isInRole`) | Refused |
| Database user of the application | Database owner | Limited user: can change records, not the structure |

## Known gap, same as SOLA State Land
A contact or agent marked as protected (`redact_code`) is hidden on the job itself, but the job lists still show the name. The list query reads names directly.

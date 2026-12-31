# SOLA core

A shared, web based core for SOLA Registry and SOLA State Land, being built by ILIS-Development from FAO's open source SOLA software.
Not an official FAO project. **Early work: a first trial only, not for real use.** It can log in, and find, open, create and change a job, add documents to it, work on its notification and objection tasks, and record how notices were served, as State Land or as Registry.

## Aim
One set of server code and one database structure. Settings decide whether an installation runs as Registry, State Land or both.
Each installation keeps its own database.

- Registry's behaviour is the reference: it is the default, and State Land's differences are kept separate and listed in
  [docs/behaviour-differences.md](docs/behaviour-differences.md).
- The code is moved to current Java the way FAO's community already did for SOLA Community Server.
- Target: Java 21, Jakarta EE 11, Payara 7, PostgreSQL 16 with PostGIS, web pages in Jakarta Faces with PrimeFaces, map editing with OpenLayers.
- Desktop clients and their SOAP services are not included. They remain available in FAO's releases.

## Where the code comes from
See [ORIGINS.md](ORIGINS.md). FAO's copyright and licence headers are kept unchanged.

## Building and trying it
Needs only Docker. The database is not included: restore a State Land database (demo data) into the `db` service.

1. `build/build.sh` compiles, runs the unit tests and makes `web/target/sola.war`.
2. Make a folder with two password files, `db_owner_password` and `db_app_password`, and give its path in `SOLA_SECRETS`.
3. In `deploy`: `docker compose up -d --wait db`, restore the database, run the scripts in `db/` in order, then `docker compose up -d --build web`.
4. Open `http://127.0.0.1:8088/sola/`. The scripts in `test/` check a running trial.

Before real use it needs HTTPS (with the session cookie marked secure).

## Working here
`main` is protected: every change is made on a branch and merged by pull request. A change to an action that exists in both applications needs a test
of its present behaviour first. No passwords, keys or real land records in this repository.

## Licence
BSD 3-Clause, as FAO's SOLA software: see [LICENSE](LICENSE).

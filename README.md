# SOLA core

A shared, web based core for SOLA Registry and SOLA State Land, being built by ILIS-Development from FAO's open source SOLA software.
Not an official FAO project. **Early work: there is nothing to run yet.**

## Aim
One set of server code and one database structure. Settings decide whether an installation runs as Registry, State Land or both.
Each installation keeps its own database.

- Registry's behaviour is the reference: it is the default, and State Land's differences are kept separate and listed in
  [docs/behaviour-differences.md](docs/behaviour-differences.md).
- The technical foundation comes from SOLA Community Server, which FAO's community has already moved to current Java.
- Target: Java 21, Jakarta EE 11, Payara 7, PostgreSQL 16 with PostGIS, web pages in Jakarta Faces with PrimeFaces, map editing with OpenLayers.
- Desktop clients and their SOAP services are not included. They remain available in FAO's releases.

## Where the code comes from
See [ORIGINS.md](ORIGINS.md). FAO's copyright and licence headers are kept unchanged.

## Working here
`main` is protected: every change is made on a branch and merged by pull request. A change to an action that exists in both applications needs a test
of its present behaviour first. No passwords, keys or real land records in this repository.

## Licence
BSD 3-Clause, as FAO's SOLA software: see [LICENSE](LICENSE).

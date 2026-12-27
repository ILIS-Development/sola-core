# Payara 7 (Java 21) with the SOLA core web application. Build it first with build/build.sh.
FROM payara/server-full@sha256:2276275bd95d129636a7c2d2066301949b863abe345abec64f27c1804809982b
ADD --chown=payara:payara --chmod=644 --checksum=sha256:9776fca62dfc84f312d5c1aff9791f6f3cf56d518a8eca4a3a8dca7a95ef8881 https://repo1.maven.org/maven2/org/postgresql/postgresql/42.7.15/postgresql-42.7.15.jar /opt/payara/appserver/glassfish/domains/domain1/lib/postgresql.jar
COPY --chown=payara:payara deploy/post-boot-commands.asadmin /opt/payara/config/
COPY --chown=payara:payara --chmod=755 deploy/start.sh /opt/payara/start.sh
COPY --chown=payara:payara web/target/sola.war /opt/payara/deployments/sola.war
ENTRYPOINT ["/opt/payara/start.sh"]

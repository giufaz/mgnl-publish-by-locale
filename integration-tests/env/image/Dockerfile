# Magnolia Community Edition for the integration tests: the official Tomcat image plus the Magnolia webapp from
# Magnolia's public Nexus, unpacked as magnoliaAuthor. ../entrypoint.sh adds the public instance and the module.
FROM tomcat:10.1-jdk17-temurin

ARG MGNL_VERSION
ARG NEXUS=https://nexus.magnolia-cms.com/repository/public

RUN set -eux; \
    test -n "${MGNL_VERSION}"; \
    WAR=magnolia-community-webapp; \
    URL="${NEXUS}/info/magnolia/bundle/${WAR}/${MGNL_VERSION}/${WAR}-${MGNL_VERSION}.war"; \
    curl -fsSL -o /tmp/mgnl.war "${URL}"; \
    echo "$(curl -fsSL "${URL}.sha1" | cut -c1-40)  /tmp/mgnl.war" | sha1sum -c -; \
    rm -rf /usr/local/tomcat/webapps/*; \
    mkdir -p /usr/local/tomcat/webapps/magnoliaAuthor /data; \
    cd /usr/local/tomcat/webapps/magnoliaAuthor && jar xf /tmp/mgnl.war; \
    rm -f /tmp/mgnl.war; \
    chmod -R a+rwX /usr/local/tomcat /data

VOLUME /data
EXPOSE 8080

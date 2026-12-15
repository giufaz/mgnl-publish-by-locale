#!/bin/bash
# Start of the test container: author and public in one Tomcat, both with the jars of ./jars, everything they write
# under /data (author in /data/author, public in /data/public). The author publishes to the public.
set -euo pipefail
WEBAPPS=/usr/local/tomcat/webapps
[ -d "$WEBAPPS/magnoliaPublic" ] || cp -a "$WEBAPPS/magnoliaAuthor" "$WEBAPPS/magnoliaPublic"

# Magnolia reads WEB-INF/config/<webapp>/magnolia.properties before its defaults: the first definition wins
configure() { # webapp name, data folder, author instance (true | false)
  local webapp="$WEBAPPS/$1" data="$2" bootstrap=public
  [ "$3" = true ] && bootstrap=author
  rm -f "$webapp"/WEB-INF/lib/mgnl-publish-by-locale-*.jar
  cp /pblenv/jars/*.jar "$webapp/WEB-INF/lib/"
  mkdir -p "$data"/{repositories,logs,cache,tmp,history,light-modules,keys} "$webapp/WEB-INF/config/$1"
  cat > "$webapp/WEB-INF/config/$1/magnolia.properties" <<EOP
magnolia.bootstrap.authorInstance=$3
magnolia.bootstrap.dir=WEB-INF/bootstrap/$bootstrap WEB-INF/bootstrap/common
magnolia.repositories.home=$data/repositories
magnolia.repositories.jackrabbit.config=WEB-INF/config/repo-conf/jackrabbit-bundle-h2-search.xml
magnolia.logs.dir=$data/logs
magnolia.cache.startdir=$data/cache
magnolia.upload.tmpdir=$data/tmp
magnolia.exchange.history=$data/history
magnolia.resources.dir=$data/light-modules
magnolia.author.key.location=$data/keys/magnolia-activation-keypair.properties
magnolia.password.manager.key.location=$data/keys/magnolia-password-manager-keypair.properties
magnolia.update.auto=true
magnolia.develop=false
magnolia.bootstrap.samples=true
magnolia.superuser.bootstrap.password=${MGNL_SUPERUSER_PASSWORD:-superuser}
EOP
}
configure magnoliaAuthor /data/author true
configure magnoliaPublic /data/public false

# The author's publication receiver
mkdir -p /data/mp
cat > /data/mp/microprofile-config.properties <<EOP
magnolia.publishing.receivers[0].name=magnoliaPublic
magnolia.publishing.receivers[0].url=http://localhost:8080/magnoliaPublic
magnolia.publishing.receivers[0].enabled=true
EOP
echo "magnolia.config.locations=/data/mp" >> "$WEBAPPS/magnoliaAuthor/WEB-INF/config/magnoliaAuthor/magnolia.properties"

export CATALINA_OPTS="-Xms512m -Xmx${JAVA_XMX:-3g} -Djava.awt.headless=true -Dfile.encoding=UTF-8"
exec "$@"

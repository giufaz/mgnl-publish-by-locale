# mgnl-publish-by-locale 0.2.0: install from these files

Publication of pages and content items one language at a time, for **Magnolia 6.4.x** (Java 17+), Community Edition and DX Core. The module is not on Maven Central yet: these files let you install it without building it.

Files:
- `mgnl-publish-by-locale-0.2.0.jar`: the module
- `mgnl-publish-by-locale-0.2.0.pom`: its pom
- `mgnl-publish-by-locale-0.2.0-sources.jar`: the sources (optional, for the IDE)

## 1. Put it in your local Maven repository

From the folder with the three files.

Linux, macOS, Windows Command Prompt:

```
mvn install:install-file -Dfile=mgnl-publish-by-locale-0.2.0.jar -DpomFile=mgnl-publish-by-locale-0.2.0.pom -Dsources=mgnl-publish-by-locale-0.2.0-sources.jar
```

Windows PowerShell (`--%` keeps PowerShell from splitting the `-D` arguments at the dots):

```
mvn --% install:install-file -Dfile=mgnl-publish-by-locale-0.2.0.jar -DpomFile=mgnl-publish-by-locale-0.2.0.pom -Dsources=mgnl-publish-by-locale-0.2.0-sources.jar
```

It ends up in `~/.m2/repository/io/github/giufaz/mgnl-publish-by-locale/0.2.0/`, as if it had been downloaded. On a build server, or for a team, upload the same three files to your own Maven repository instead.

## 2. Add the dependency

In the pom of the webapp that builds the Magnolia war (author and public):

```xml
<dependency>
  <groupId>io.github.giufaz</groupId>
  <artifactId>mgnl-publish-by-locale</artifactId>
  <version>0.2.0</version>
</dependency>
```

Build and start Magnolia: the module `publish-by-locale` installs itself (confirm the web installer if it asks). No app changes until you turn it on.

Without Maven: copy the jar into `WEB-INF/lib` of the author and public webapps. It needs no other library.

## 3. Turn it on for an app

The site of the content must have i18n enabled with at least two locales.

In any of your modules (Maven or light module), create `decorations/publish-by-locale/config.yaml`:

```yaml
apps:
  my-content-app:               # the app name
    nodeTypes: [myns:myItem]    # node type(s) of the app's items (content types: the model's nodeType)
  pages-app:                    # the Pages app: a preset, off by default
    enabled: true
```

The change applies in a few seconds, without a restart. In the app, select an item and click **Publish by locale** or **Unpublish by locale**; the column **Language status** shows the state of each language.

Headless: on the public instance, `/.rest/delivery/<endpoint>/<path>?lang=fr` answers 404 for a language that is not published.

DX Core: in an app whose Publish goes through Magnolia's approval workflow, the two actions send a request for approval; the approval publishes the content as it was when the request was sent.

Known limit: with transactional publishing (the default sender of DX Core), a publication that is rolled back can make the languages withdrawn from that item visible again until it is published by locale again.

All the options and how it works: see the README of the project, https://github.com/giufaz/mgnl-publish-by-locale

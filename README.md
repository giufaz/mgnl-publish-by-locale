# Publish by Locale for Magnolia

A Magnolia 6.4 module to publish a page or a content item **one language at a time**. The editor puts online the changes of the languages they pick, and the other languages stay exactly as they were published. A language can also be withdrawn from the public instance without unpublishing the page.

> Status: latest release `0.2.0`, distributed from this repository ([dist/](dist/)): see its INSTALL.md. Built and tested on Magnolia 6.4.12 (Community Edition and DX Core), Java 17 or later.

## What it does

Magnolia translates content **property by property**: `title`, `title_fr`, `title_de` live on the same node, and Magnolia's Publish puts all of them online at once. A French translation that is ready has to wait for the German one, or the German draft goes online with it.

The module adds **Publish by locale** and **Unpublish by locale**. A publication by locale builds what goes online from two sides: the picked languages as they are on the author, the other languages as they are online now. The result is written as a version of the page and published with Magnolia's own publication.

```
# Example: French is published on its own.

summer-sale            author          online before     online after "Publish by locale: French"
├── title              Summer sale     Summer sale       Summer sale            (English, not picked: as online)
├── title_fr           Grandes soldes  Soldes d'été      Grandes soldes         (French, picked: from the author)
└── title_de           Sommer (draft)  Sommerverkauf     Sommerverkauf          (German, not picked: as online)
```

### What editors get

In the content apps where the module is enabled:

- **"Publish by locale"**: pick the languages, see the state of each one (published, modified, not published) and publish only those.
- **"Unpublish by locale"**: withdraw some languages; the page stays online in the others. Withdrawing the default language unpublishes the whole item, as Magnolia's Unpublish does, and the dialog says so.
- A **"Language status" column** shows one mark per language, in the colours of Magnolia's status: green published, yellow modified, red not published. The tooltip lists every language with its name and state.
- Magnolia's own **status stays honest**: an item is green only when every language is online and up to date.
- With **Magnolia's approval workflow** (DX Core), the two actions send a request instead of publishing: the content is fixed when the editor sends it, and published when the task is approved.

![The "Publish by locale" dialog: French is modified, two languages were never published](docs/images/publish-dialog.png)

![The items app with the "Language status" column and the two actions](docs/images/browser.png)

**What goes online with which language.** This is the part to know from the first day:

| What the editor changed | When it goes online |
|---|---|
| A translated field (`title_fr`) or a translated sub-node (`address_fr`) | When that language is published |
| A field that is the same for every language (an image, a product code) | When the **default language** is published |
| A block added, removed or moved (a component on a page) | With the **next publication, whichever language** |

The structure of a page is one for all languages: a new block can go online with French and show up empty in English until English is published.

### What developers get

**In the front end**

- **A language that is not published is not there.** The Delivery API v2 answers **404** for it, with no fallback to the default language, and leaves the item out of lists (`@nodes`) and query results in that language. Totals and paging count what is left.

  ```
  GET /.rest/delivery/items/summer-sale?lang=fr   -> 200, the French published last
  GET /.rest/delivery/items/summer-sale?lang=it   -> 404, Italian is not published
  GET /.rest/delivery/items?lang=it               -> the list without summer-sale
  ```

- **Nothing else changes in the response.** A published language is served exactly as Magnolia serves it, with Magnolia's own i18n and fallback between fields.

**In Magnolia**

- **Nothing to change in your apps.** An app gets the two actions and the column with a few lines of configuration; its definition files stay as they are.
- **Magnolia's own publication.** A publication by locale is an ordinary version published by Magnolia's command, so receivers, publication logs and versions work as usual. Magnolia's Publish and Unpublish stay there and work as always.
- **One property, no data model.** The module keeps one JSON property on the published nodes, `mgnl:pbl-state`, which says which languages are not published. No node type, mixin or workspace of its own.
- **Configuration at runtime.** A change of the module configuration applies in a few seconds, without a restart.

## Try it in your browser

The rules are easier to see than to read. The **[publish simulator](https://giufaz.github.io/mgnl-publish-by-locale/simulator.html)** is one HTML page, nothing to install: build a page with translated fields, sub-nodes and components on the author side, pick the languages and press "Publish by locale". It shows what goes online, what stays as it was, and which languages Delivery would hide. Magnolia's own Publish and Unpublish are there too, to compare.

## How to set it up

**Requirements:** Magnolia 6.4.x, Java 17, a site definition with more than one locale.

**1. Add the module to your local Maven repository.** Open a terminal in the folder [dist/mgnl-publish-by-locale-0.2.0/](dist/mgnl-publish-by-locale-0.2.0/). Then install the jar, its pom and the sources with the following command:

```
mvn install:install-file -Dfile=mgnl-publish-by-locale-0.2.0.jar -DpomFile=mgnl-publish-by-locale-0.2.0.pom -Dsources=mgnl-publish-by-locale-0.2.0-sources.jar
```

For more details, and for the command to use in Windows PowerShell, see [INSTALL.md](dist/mgnl-publish-by-locale-0.2.0/INSTALL.md).

**2. Add the module to your project**, on the author and the public instance:

```xml
<dependency>
  <groupId>io.github.giufaz</groupId>
  <artifactId>mgnl-publish-by-locale</artifactId>
  <version>0.2.0</version>
</dependency>
```

On the next start Magnolia installs the module `publish-by-locale`. Nothing changes in your apps until you enable them.

**3. Enable your content apps.** The module has one config file, which you change with a decoration in your own module (Maven or light module): `<your-module>/decorations/publish-by-locale/config.yaml`.

```yaml
apps:
  products:                   # the app name
    nodeTypes: [myns:product] # the item types that are published by locale
  pages-app:                  # Magnolia's Pages app: a preset, off by default
    enabled: true
```

That is enough for a content-types app, for most hand-written content apps and for the Pages app. The two actions go right after Magnolia's Publish and Unpublish buttons, and the column right after Magnolia's "Status" column. The change applies in a few seconds, without a restart.

**4. Options.** All optional:

```yaml
excludedNodeTypes: [myns:oneLanguage]  # never published by locale (primary type, supertype or mixin), in every app
stateCache:
  maxIdleDays: 14                      # the column keeps the states it computed in memory; 0 = keep nothing
apps:
  products:
    enabled: false                     # false = the app stays as it is
```

Things to know:

- The actions are available with write permission, on items that are not marked for deletion, on a site with two languages or more.
- `excludedNodeTypes` is for items that live in a multilingual site but have one language only.

**5. Approval workflow (DX Core).** Nothing to configure: in each app the two actions do what Magnolia's own Publish action of that app does. Where it sends a request for approval (the Pages app on DX Core), they send one too, with the languages in the task's comment ("Publish by locale: fr, de"). On an instance without the workflow module they always publish at once. The module needs no enterprise jar.

**6. Delivery.** Nothing to configure: the module acts on every Delivery API v2 endpoint of the public instance. Two rules for the front end:

- **Always send `lang`.** Magnolia's cache stores Delivery answers by URL, not by the `Accept-Language` header.
- **Treat 404 as "not available in this language".** The module never falls back to another language; the front end decides what to show.

## How it works

![How it works: the module config decorates the enabled apps; an editor publishes French only; the module writes a merged version with a stamp and Magnolia publishes it; on the public instance a response filter hides the languages the stamp lists as not published](docs/images/how-it-works.png)

Three parts:

1. **The merged version.** The picked languages from the author, the other languages as online, in the author's structure. It is written as a version of the item, with the stamp `mgnl:pbl-state`, and published by Magnolia.
2. **A decoration of the content apps you enable.** The module adds the actions and the column to the app definitions at runtime, the way a YAML decoration would. Your app definitions are not touched.
3. **A response filter on the Delivery API.** Magnolia's endpoint does its work, then the filter answers 404 for a language the stamp lists as not published and leaves it out of lists.

Details, flows and what to expect on Magnolia updates: [Module architecture](docs/module-architecture.md).

## Demo and tests

- **Demo.** The module `mgnl-publish-by-locale-demo` ([demo/](demo/)) has a site with five languages, a content app "Items", a page template and Delivery endpoints. **Never install it on a real instance:** it has a REST endpoint that runs Groovy scripts, for the tests.
- **Integration tests.** About 65 scenarios against the engine, the Delivery API and the AdminCentral UI, on a fresh Magnolia in Docker: `integration-tests/run.sh`. They are also the quickest way to get a running demo: `integration-tests/run.sh --keep` leaves Magnolia on `http://localhost:8064/magnoliaAuthor` (superuser / superuser). See [integration-tests/](integration-tests/README.md).

## Roadmap

- [Known limits and risks](docs/known-limits-and-risks.md)
- [Planned improvements](docs/planned-improvements.md)

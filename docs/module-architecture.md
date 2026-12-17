# Module architecture

How the module works inside, for developers who want to extend it, debug it or judge what a Magnolia update means for it. For installation and configuration see the [README](../README.md).

## The idea

The module has four parts:

| Part | Package | What it does |
|---|---|---|
| Engine | `com.giufaz.magnolia.localepublishing.publication`, `...merge`, `...jcr`, `...state` | Reads the item, merges it by locale, writes the merged version with its stamp, publishes it |
| Approval workflow | `...workflow` | Sends a request instead of publishing, where the app's Publish goes through Magnolia's approval workflow |
| Content apps | `...ui`, `...ui.activation`, `...column` | Decorates the enabled apps: the two actions, their dialogs, the "Language status" column |
| Delivery | `...delivery` | Hides the languages that are not published in the Delivery API v2 |

The engine is the core: `NodePublisherByLocale` (publish, unpublish, requests) and `NodeStatusService` (the status of each language) are Magnolia components that your own code can call, without any app enabled.

## The stamp

![The stamp: the same JSON text on the author node, in the merged version and on the public node](images/architecture-stamp.png)

The module keeps one piece of data: the property `mgnl:pbl-state`, a JSON text, on every item it has published by locale.

- **Computed once,** in the merged version, and never copied from the author node. It reaches the public instance with the version, and the author gets the same text right after the publication.
- **`node`** says which node it was written for: its identifier, its parent, its name and its `mgnl:lastModified` in that version. **`locales`** gives the state of each language right after the publication: `published`, `modified` (online, but the author has newer content) or `notPublished`. A language missing from the map is served.
- **Each reader compares it with the node it is on.** On the public instance it counts when the identifier and `mgnl:lastModified` match: the `notPublished` languages are then hidden. On the author, the column and the dialogs use it only while it is still exact, and compute the states again otherwise.

**The author's modification date.** After a publication by locale that leaves a language behind (`modified` or `notPublished`), the module sets the author's `mgnl:lastModified` to the publication date Magnolia just wrote (`mgnl:lastActivated`). Why:

- Magnolia then shows the item as "modified", never as published, while a language is behind. Its own Publish therefore makes a new version from the author and puts every language online, instead of sending the partial version again.
- The author node no longer matches the stamp it carries, so a copy of it sent by Magnolia's Publish is served in every language.

When every language is published, the date is not changed and the item is green.

## Publishing by locale

### The merge

The item is read as a tree: the nodes published with it (areas, components, nested content nodes: Magnolia's default publication rule, never sub-pages) and their properties. Each part belongs to a language or to the structure:

| Part | Belongs to | Example |
|---|---|---|
| A property or a node with a locale suffix of the site | That language; a suffixed node is one leaf as a whole | `title_fr`, `address_fr/` |
| A property without suffix | The default language | `title`, `code` |
| An uploaded file without suffix | The default language, as a whole | `image/` (`mgnl:resource`) |
| A node without suffix, its order and its `jcr:` / `mgnl:` properties | The structure: no language | `main/`, `main/0/` |

**The merged version = the author's structure, filled with the picked languages from the author and the other languages from what is online.** Nodes are matched by identifier, so a block that was moved keeps the online values of every language. A block removed on the author leaves the public in every language.

Before writing anything, the engine refuses with a message: an item marked for deletion, a site with one language, a parent that is not published, a first publication without the default language, a moved or renamed item without the default language, a language that is not one of the site's, an excluded node type, a request that is waiting.

### Flow

```mermaid
sequenceDiagram
    participant D as Dialog
    participant P as NodePublisherByLocale
    participant I as NodeInspector
    participant M as NodeMergerByLocale
    participant W as MergedVersionWriter
    participant C as Magnolia publication command
    D->>P: publish(workspace, path, [fr])
    P->>P: lock the item, check the refusals
    P->>I: inspect(node)
    I-->>P: the author tree, and what is online (the last published version and its stamp)
    P->>M: merge(author, online, [fr])
    M-->>P: merged tree
    P->>W: write(merged tree, stamp)
    W-->>P: version 1.4
    P->>C: publish version 1.4
    C-->>P: published (mgnl:lastActivatedVersion = 1.4)
    P->>P: write the stamp on the author, and the modification date if a language is behind
```

- The version is written through Magnolia's working copy of the item (its versioned node), then checked in: it gets Magnolia's own version history and limit.
- The command is `publish` on Community Edition and `personalizationActivation` where DX Core has it (it also publishes the page variants of personalization). The engine checks that the version it wrote is the one Magnolia published, and fails otherwise.
- **Unpublish by locale** is the same flow: the content online is published again, with the picked languages added to `notPublished`. Picking the default language runs Magnolia's Unpublish of the whole item.

### Approval workflow

![Publish by locale: published now, or a request for approval, depending on what the app's own Publish does](images/architecture-publication.png)

`PublicationModes` looks at the app's own Publish action: if it runs a command of the catalog `workflow`, or opens a dialog that does, the two actions send a request. On an instance without the workflow module everything is published at once.

```mermaid
sequenceDiagram
    participant D as Dialog
    participant P as NodePublisherByLocale
    participant A as MagnoliaApprovalWorkflow
    participant T as Tasks app (approver)
    participant C as ApprovedPublicationCommand
    D->>P: requestPublication(workspace, path, [fr], comment)
    P->>P: write the merged version now: the content is fixed
    P->>A: launch(request: version, languages, comment)
    A->>T: Magnolia's task "publish", comment "Publish by locale: fr"
    Note over T: later
    T->>C: approve
    C->>P: publishApproved(version, requestor)
    P->>P: publish that version, write the stamp on the author
```

- `MagnoliaApprovalWorkflow` is the only class that uses Magnolia's workflow module. It is loaded by name (module config `approvalWorkflowClass`), so the module compiles and runs without any enterprise jar.
- The request uses Magnolia's own processes and tasks; only the command run at approval is the module's (`publishApproved` in the module's command catalog).
- One request at a time per item: while one waits (by locale or Magnolia's own), another publication or unpublication by locale is refused with a message.

## Content apps

### Activation

```mermaid
sequenceDiagram
    participant M as Magnolia
    participant Mod as PublishByLocaleModule
    participant Act as AppActivation
    participant Ch as Magnolia's decorator chain
    participant Tr as AppActionsTransformer
    M->>Mod: start (also after every config change)
    Mod->>Act: apply(apps)
    Act->>Act: wait 1 s for the last call, <br> then resolve the configuration
    Act->>Ch: add or replace one decorator per changed app <br> (fire REREGISTERED)
    rect rgba(128, 128, 128, 0.15)
        Note over Ch: an editor opens an app
        Ch->>Tr: transform(raw definition, node types)
        Tr-->>Ch: decorated copy
        Ch-->>M: app descriptor
    end
```

- The module config (`config.yaml`, changed by decoration) is read into `PublishByLocaleModule`. Magnolia restarts the module when the config changes, so a change applies without a restart of the instance.
- `AppActionsDecorator` is one Java decorator per enabled app, added to the same chain that holds the YAML decorations. The app registry is not replaced, so the module works next to other modules that decorate the same apps.
- `AppActionsTransformer` works on the raw definition (the YAML as a map), the same steps as a YAML decoration. The app's own files are never changed, and only the apps whose config changed are touched.

**What the transformer adds to an enabled app:**

| In the browser | How |
|---|---|
| "Publish by locale", "Unpublish by locale" | Actions `publishByLocale`, `unpublishByLocale`, available with write permission, on the configured node types, not on deleted items, on a site with two languages or more |
| Their buttons | Right after Magnolia's Publish / Unpublish buttons in every section that has them; an app without them gets a group of its own |
| "Language status" column | `localeStatusColumn`, right after Magnolia's status column (at the end of a view without one) |

Actions or a column wired by hand in a YAML decoration are recognised (by name, class or type) and kept as they are: nothing is added twice.

### The "Language status" column

The column never writes to the repository. For each row it takes, in this order: the states it already has in memory; the stamp on the node while it is exact; "not published" for every language of an item that was never published; otherwise the exact check (the item against its last published version), whose result is kept in memory. An entry in memory is used only while the item's modification date, publication date, published version, path and site languages are those it was stored for.

## Delivery

```mermaid
sequenceDiagram
    participant C as Client
    participant E as Magnolia Delivery endpoint
    participant F as HiddenLocaleResponseFilter
    participant S as PublicationStampReader
    C->>E: GET /delivery/items/summer-sale?lang=it
    E->>F: response with the node
    F->>S: is "it" not published on this node?
    alt not published
        F-->>C: 404
    else published
        F-->>C: the node, with its hidden children left out
    end
```

- `HiddenLocaleResponseFilter` is a JAX-RS response filter on the Delivery API v2. It runs after Magnolia's endpoint, before Magnolia's own i18n filter, and before the response is written as JSON.
- A single node answers 404; a list or a query result leaves out the hidden nodes (totals and paging count what is left); a served node leaves out its hidden children.
- **It steps aside** when the request has no language, asks for `lang=all` or for a version.
- If anything fails, the response stays as Magnolia built it: the delivery never goes down because of the module.

## Magnolia updatability

**In short:** most of the module sits on public Magnolia APIs (commands, versions, definitions and decorations, availability rules, columns, JAX-RS filters, i18n and sites). A few points rely on names or internals, and are guarded.

### Points to watch

| Point | Why | What happens if it breaks |
|---|---|---|
| **Two private fields of Magnolia's registry** (`AbstractRegistry.configurationSource`, `CompositeConfigurationSource.delegates`), read to add the decorators to the chain | Magnolia 6.4 has no public way to add a decorator from Java | The module logs one ERROR and leaves every app as it is; the actions and the column can be added by hand with a YAML decoration |
| **The workflow module, called by name** (`WorkflowManager.launch`, processes `reviewForPublication` / `reviewForUnpublication`) | Not on the public Nexus, so the module does not compile against it | Requests fail with a message; direct publication keeps working |
| **The publication command names** (`publish`, `personalizationActivation`) and Magnolia's version properties (`mgnl:lastActivatedVersion`) | Names, not a Java contract | The engine checks that the version it wrote was published, and fails with a message otherwise |
| **Order of the Delivery response filters** | The filter's priority (5400) puts it before Magnolia's i18n filter (5001); the order is a number, not a contract | A hidden language could be served. Covered by the integration tests |

### What to do on a Magnolia update

1. Run the integration tests against the new version: `MGNL_VERSION=<version> integration-tests/run.sh`. They cover the points above, and fail on any WARN or ERROR of the module in the Magnolia log.

Or by hand:

1. Start the instance and look for ERROR or WARN lines with `[publish-by-locale]` in the log.
2. Open an enabled app: the two actions and the column are there; publish one language.
3. Ask the Delivery API for that item in a language that is not published: 404.

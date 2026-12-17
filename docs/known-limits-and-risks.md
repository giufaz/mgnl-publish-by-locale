# Known limits and risks

This page lists the limits and risks of the module: what it does not do today, what to watch for, and the limits that are there by design. Planned work is in [Planned improvements](planned-improvements.md).

## Scope

- **Magnolia 6.4 only.** The module uses the `jakarta` APIs of Magnolia 6.4. There is no 6.3 (`javax`) build.
- **Built and tested on Magnolia 6.4.12**, Community Edition (unit and integration tests) and DX Core (the approval workflow and the Pages app).
- **For translations, not for localization.** An item has one structure for every language: a block added or removed goes online with the next publication, whatever language is picked. Pages that differ from country to country need other tools.
- **One item at a time.** Publish by locale and Unpublish by locale act on the selected page or item, not on its sub-pages.
- **A language comes from the site definition.** The languages offered are those of the site the item is mapped to; content outside every site mapping uses the fallback site. `de` and `de_CH` are two independent languages.

## Headless only (by design)

The module serves headless front ends: only the **Delivery API v2** hides a language that is not published. The following show every language stored on the public instance, and there is no plan to change it:

- pages rendered by Magnolia's templates (FreeMarker);
- the GraphQL API, the nodes API and search indexes;
- Delivery requests with `lang=all` (Magnolia's raw mode) or for a version.

## Delivery API

- **No fallback.** A language that is not published answers 404; the front end decides what to show. A request without a language gets the default language, which is never hidden while the item is published.
- **References are not checked.** An item referenced by the served item, and resolved by the endpoint's reference resolvers, is served also when it is not published in the requested language.
- **No check of the parent pages.** A page is hidden in a language only when it is itself not published in that language; a sub-page can be online in a language its parent is not.
- **A language added to the site later** is visible on the items already published, with whatever values they have in it.
- **On an error the module steps aside:** it logs it and lets Magnolia's answer through, so a language that is not published can then be shown.

## Publishing

- **Transactional publishing (DX Core's default sender).** When a publication by locale fails on one public instance and is rolled back, Magnolia's rollback rewrites the item's modification date there, so its stamp no longer matches and the languages that were not published are served again. Workaround: publish the item by locale again once the public instance is reachable. A fix is planned.
- **Magnolia's Publish is not blocked by a waiting request.** While a request by locale waits for approval, Magnolia's own Publish of the same item is accepted: the last approval wins.
- **One request at a time per item** with the approval workflow. A failed task counts as waiting until it is retried or aborted.
- **Magnolia's Publish puts every language online,** also a language withdrawn by locale. That is the intended way to "publish everything".
- **The author's modification date changes.** While a language is behind, the item's `mgnl:lastModified` on the author is its last publication date (see [Module architecture](module-architecture.md#the-stamp)). Tools that read that date (reports, exports, searches by date) see it.
- **An item exported from the public instance and imported into the author** carries a stamp that matches it: Magnolia's Publish then keeps its hidden languages hidden, until the next publication by locale.

**Not supported yet:** Swift Publication workspaces and Content Locking (locked pages). Scheduled publication and personalization variants are not tested.

## Content apps

- **The decoration relies on two private fields of Magnolia's registry.** If a Magnolia version changes them, the module logs one ERROR and leaves the apps as they are; the actions and the column can then be added by hand with a YAML decoration.
- **An open app keeps its action bar** until it is closed and opened again: a config change shows in the apps opened afterwards.
- **The column's memory is per instance** and lost at a restart; it fills again as rows are shown. With many languages the marks that do not fit are not shown: the tooltip lists all of them.

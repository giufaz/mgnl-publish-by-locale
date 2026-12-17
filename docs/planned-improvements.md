# Planned improvements

Work planned for version 1.1, most important first. Nothing here has a date. The limits these items address are described in [Known limits and risks](known-limits-and-risks.md).

1. **Transactional publishing.** Keep the languages that are not published hidden after a publication by locale that is rolled back on a public instance. The plan: a handler on Magnolia's publication event that reads the item's original dates from the transaction's backup and sets them back after the rollback, so the stamp matches again.
2. **References in the Delivery API.** An item referenced by the served item, at any depth, is left out when it is not published in the requested language. Example: `promo` refers to `relatedPromo`, which is not published in German; `promo?lang=de` then comes without it.
3. **Publish and Unpublish by locale with sub-pages.** One action for a page and the pages below it, as Magnolia's "Publish incl. subpages" does. How to treat the sub-pages that were never published or have a waiting request is still to be decided.

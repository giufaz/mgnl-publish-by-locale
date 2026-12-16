@reading
Feature: Reading nodes for the merge, on real JCR content: what is a leaf, what is a branch, and a version reads like its node

  # Pages and items are created with the driver (lib.groovy: samplePage, sampleItem); a version made with Magnolia's
  # VersionManager stands for what is online, as the base of a merge. Site locales of the demo: en (default), fr, de, de_CH, it.

  Background:
    * def id = java.util.UUID.randomUUID().toString().substring(0, 8)
    * def page = '/page-' + id
    * def item = '/item-' + id

  Scenario: the demo site's locales, for a page and for an item of the content app
    * mgnl('author', "create('website', '" + page + "', samplePage())")
    * mgnl('author', "create('pblitems', '" + item + "', sampleItem())")
    * match mgnl('author', "siteLocales('website', '" + page + "')") == ['en', 'fr', 'de', 'de_CH', 'it']
    * match mgnl('author', "siteLocales('pblitems', '" + item + "')") == ['en', 'fr', 'de', 'de_CH', 'it']

  Scenario: a page: properties and suffixed nodes are leaves of their locale, areas and blocks are branches, sub-pages are left out
    * mgnl('author', "create('website', '" + page + "', samplePage())")
    * def b = mgnl('author', "branch('website', '" + page + "')")
    * match b.name == page.substring(1)
    * match b.leaves.title contains { locale: 'en', isNode: false }
    * match b.leaves.title_fr contains { locale: 'fr', isNode: false }
    * match b.leaves.address_fr contains { locale: 'fr', isNode: true }
    # a binary resource is one value: a leaf of the default locale
    * match b.leaves.photo contains { locale: 'en', isNode: true }
    * match karate.keysOf(b.leaves) contains only ['title', 'title_fr', 'title_de', 'address_fr', 'photo']
    * match b.fingerprint contains 'mgnl:template'
    * match b.branches[*].name == ['main']
    * match b.branches[0].branches[*].name == ['0', '1']
    * match b.branches[0].branches[0].leaves.headline_de contains { locale: 'de', isNode: false }

  Scenario: an item: a multifield entry is a branch with its own translated leaves, a multi-value is one leaf
    * mgnl('author', "create('pblitems', '" + item + "', sampleItem())")
    * def b = mgnl('author', "branch('pblitems', '" + item + "')")
    * match b.leaves.title_de_CH contains { locale: 'de_CH' }
    * match b.leaves.tags contains { locale: 'en', isNode: false }
    * match b.leaves.file contains { locale: 'en', isNode: true }
    * match b.branches[0].name == 'links'
    * match b.branches[0].branches[0].leaves.label_fr contains { locale: 'fr' }

  Scenario Outline: a version reads exactly like its node (<ws>): same identifiers, name, leaves and branches
    * def path = '/<prefix>-' + id
    * mgnl('author', "create('<ws>', '" + path + "', <spec>)")
    * def version = mgnl('author', "addVersion('<ws>', '" + path + "')").name
    * match mgnl('author', "versionBranch('<ws>', '" + path + "', '" + version + "')") == mgnl('author', "branch('<ws>', '" + path + "')")

    Examples:
      | ws       | prefix | spec         |
      | website  | page   | samplePage() |
      | pblitems | item   | sampleItem() |

  Scenario: against a version, only the locale that changed is modified; a save without changes modifies nothing
    * def call = function(s) { return mgnl('author', s.replace(/ITEM/g, item)) }
    * call("create('pblitems', 'ITEM', sampleItem())")
    * def version = call("addVersion('pblitems', 'ITEM')").name
    * def upToDate = function() { return call("upToDate('pblitems', 'ITEM', '" + version + "')") }
    * match upToDate() == ['en', 'fr', 'de', 'de_CH', 'it']
    * call("edit('pblitems', 'ITEM', [:])")
    * match upToDate() == ['en', 'fr', 'de', 'de_CH', 'it']
    * call("edit('pblitems', 'ITEM', [title_fr: 'T fr 2'])")
    * match upToDate() == ['en', 'de', 'de_CH', 'it']
    # deep in a multifield entry: still French
    * call("edit('pblitems', 'ITEM/links/links0', [label_fr: 'L0 fr 2', label_de: 'L0 de'])")
    * match upToDate() == ['en', 'de_CH', 'it']
    # a binary and a shared value belong to the default locale
    * call("edit('pblitems', 'ITEM/file', ['jcr:data': 'v2'.bytes])")
    * match upToDate() == ['de_CH', 'it']

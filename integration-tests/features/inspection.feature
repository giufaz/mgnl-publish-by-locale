@inspection
Feature: What is online and the status of each locale, on real versions: the base of the next merge

  # status(ws, path) is what the dialogs and the column ask (NodeStatusService): the base (where what is online comes
  # from), the locales not published, moved, whether the default is required, and the status of each locale.
  # Site locales of the demo: en (default), fr, de, de_CH, it.

  Background:
    * def id = java.util.UUID.randomUUID().toString().substring(0, 8)
    * def item = '/item-' + id
    * def call = function(s) { return mgnl('author', s.replace(/ITEM/g, item)) }
    * def ALL = function(status) { return { en: status, fr: status, de: status, de_CH: status, it: status } }

  Scenario: never published: a first publication, every locale not published, the default required
    * call("create('pblitems', 'ITEM', sampleItem())")
    * def s = call("status('pblitems', 'ITEM')")
    * match s contains { base: 'NONE', defaultRequired: true, moved: false, staleStamp: '#null' }
    * match s.statuses == ALL('NOT_PUBLISHED')

  Scenario: Magnolia's Publish: every locale published; an edit makes only its locale modified, a save without changes none
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("stockPublish('pblitems', 'ITEM')")
    * def s = call("status('pblitems', 'ITEM')")
    * match s contains { base: 'VERSION', defaultRequired: false, notPublished: [] }
    * match s.statuses == ALL('PUBLISHED')
    * call("edit('pblitems', 'ITEM', [:])")
    * match call("status('pblitems', 'ITEM')").statuses == ALL('PUBLISHED')
    * call("edit('pblitems', 'ITEM', [title_fr: 'T fr 2'])")
    * match call("status('pblitems', 'ITEM')").statuses == { en: 'PUBLISHED', fr: 'MODIFIED', de: 'PUBLISHED', de_CH: 'PUBLISHED', it: 'PUBLISHED' }
    # deep in a multifield entry: still French, and German
    * call("edit('pblitems', 'ITEM/links/links0', [label_fr: 'L0 fr 2', label_de: 'L0 de'])")
    * match call("status('pblitems', 'ITEM')").statuses == { en: 'PUBLISHED', fr: 'MODIFIED', de: 'MODIFIED', de_CH: 'PUBLISHED', it: 'PUBLISHED' }
    # a binary belongs to the default locale
    * call("edit('pblitems', 'ITEM/file', ['jcr:data': 'v2'.bytes])")
    * match call("status('pblitems', 'ITEM')").statuses == { en: 'MODIFIED', fr: 'MODIFIED', de: 'MODIFIED', de_CH: 'PUBLISHED', it: 'PUBLISHED' }

  Scenario: a published version with our stamp: its locales not published come from the stamp
    * call("create('pblitems', 'ITEM', sampleItem())")
    * def w = call("writeStamped('pblitems', 'ITEM', ['en', 'fr'])")
    * call("publishVersion('pblitems', 'ITEM', '" + w.name + "')")
    * def s = call("status('pblitems', 'ITEM')")
    * match s contains { base: 'VERSION', baseVersion: '#(w.name)', moved: false }
    * match s.notPublished contains only ['de', 'de_CH', 'it']
    * match s.statuses == { en: 'PUBLISHED', fr: 'PUBLISHED', de: 'NOT_PUBLISHED', de_CH: 'NOT_PUBLISHED', it: 'NOT_PUBLISHED' }

  Scenario: "Publish incl. subpages" (no version): the author is what is online until it is edited, then it is not known
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("stockPublishUnversioned('pblitems', 'ITEM')")
    * def s = call("status('pblitems', 'ITEM')")
    * match s.base == 'AUTHOR'
    * match s.statuses == ALL('PUBLISHED')
    * call("edit('pblitems', 'ITEM', [title_fr: 'T fr 2'])")
    * def s = call("status('pblitems', 'ITEM')")
    * match s contains { base: 'UNKNOWN', problem: '#string' }
    * match s.statuses == ALL('MODIFIED')

  Scenario: renamed after Magnolia's Publish: moved, the default required, every locale modified
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("stockPublish('pblitems', 'ITEM')")
    * def renamed = call("rename('pblitems', 'ITEM', 'renamed-" + id + "')").path
    * def s = mgnl('author', "status('pblitems', '" + renamed + "')")
    * match s contains { base: 'VERSION', moved: true, defaultRequired: true }
    * match s.statuses == ALL('MODIFIED')

  Scenario: a node that carries another node's publication data, as a new live copy does: never published
    * def master = '/master-' + id
    * mgnl('author', "create('pblitems', '" + master + "', sampleItem())")
    * mgnl('author', "stockPublish('pblitems', '" + master + "')")
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("copyPublicationData('pblitems', '" + master + "', 'ITEM')")
    * def s = call("status('pblitems', 'ITEM')")
    * match s contains { base: 'NONE', defaultRequired: true }
    * match s.statuses == ALL('NOT_PUBLISHED')

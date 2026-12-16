@publication
Feature: Publication and unpublication by locale: what goes online, what stays hidden, and the author's status

  # publishByLocale / unpublishByLocale (lib.groovy) call the engine as the actions will; a refusal comes back as
  # [refused: message]. content(ws, path) on the public: its values, its children, and the locales its stamp hides (what
  # the Delivery filter will hide). Site locales of the demo: en (default), fr, de, de_CH, it.

  Background:
    * def id = java.util.UUID.randomUUID().toString().substring(0, 8)
    * def item = '/item-' + id
    * def call = function(s) { return mgnl('author', s.replace(/ITEM/g, item)) }
    * def online = function() { return mgnl('public', "content('pblitems', '" + item + "')") }
    * def statuses = function() { return call("status('pblitems', 'ITEM')").statuses }
    * call("create('pblitems', 'ITEM', sampleItem())")

  Scenario: first publication: only the picked locales go online, the others are hidden; the author stays modified
    * def r = call("publishByLocale('pblitems', 'ITEM', ['en', 'fr'])")
    * match r contains { outcome: 'PUBLISHED', firstPublication: true, keptModified: true }
    * match r.notPublished contains only ['de', 'de_CH', 'it']
    * def p = online()
    * match p.values contains { title: 'T', title_fr: 'T fr' }
    * match p.values.title_de == '#notpresent'
    * match p.notPublished contains only ['de', 'de_CH', 'it']
    * match call("versionNames('pblitems', 'ITEM')") == ['#(r.version)']
    * match call("content('pblitems', 'ITEM')").green == false
    * match statuses() == { en: 'PUBLISHED', fr: 'PUBLISHED', de: 'NOT_PUBLISHED', de_CH: 'NOT_PUBLISHED', it: 'NOT_PUBLISHED' }

  Scenario: a locale published later; then a fix of one locale leaves the others as they are online
    * call("publishByLocale('pblitems', 'ITEM', ['en', 'fr'])")
    * match call("publishByLocale('pblitems', 'ITEM', ['de'])").notPublished contains only ['de_CH', 'it']
    * match online().values contains { title_de: 'T de' }
    * call("edit('pblitems', 'ITEM', [title: 'T 2', title_fr: 'T fr 2'])")
    * call("publishByLocale('pblitems', 'ITEM', ['fr'])")
    * match online().values contains { title: 'T', title_fr: 'T fr 2', title_de: 'T de' }
    * match statuses() == { en: 'MODIFIED', fr: 'PUBLISHED', de: 'PUBLISHED', de_CH: 'NOT_PUBLISHED', it: 'NOT_PUBLISHED' }

  Scenario: every locale published: the author is green
    * def r = call("publishByLocale('pblitems', 'ITEM', ['en', 'fr', 'de', 'de_CH', 'it'])")
    * match r contains { keptModified: false, notPublished: [] }
    * match call("content('pblitems', 'ITEM')").green == true

  Scenario: unpublish a locale: the content stays online, the locale is hidden; twice is nothing to do; the default unpublishes all
    * call("publishByLocale('pblitems', 'ITEM', ['en', 'fr', 'de', 'de_CH', 'it'])")
    * match call("unpublishByLocale('pblitems', 'ITEM', ['de'])").outcome == 'HIDDEN'
    * def p = online()
    * match p.values contains { title_de: 'T de' }
    * match p.notPublished == ['de']
    * match call("unpublishByLocale('pblitems', 'ITEM', ['de'])").outcome == 'NOTHING_TO_DO'
    * match call("unpublishByLocale('pblitems', 'ITEM', ['en'])").outcome == 'UNPUBLISHED'
    * match online().exists == false

  Scenario: Magnolia's Publish after a publication by locale: every locale online, nothing hidden
    * call("publishByLocale('pblitems', 'ITEM', ['en', 'fr'])")
    * call("stockPublish('pblitems', 'ITEM')")
    * def p = online()
    * match p.values contains { title_de: 'T de', title_it: 'T it' }
    * match p.notPublished == []
    * match statuses() == { en: 'PUBLISHED', fr: 'PUBLISHED', de: 'PUBLISHED', de_CH: 'PUBLISHED', it: 'PUBLISHED' }

  Scenario: a new binary goes online only with the default locale
    * call("publishByLocale('pblitems', 'ITEM', ['en', 'fr'])")
    * call("create('pblitems', 'ITEM/photo', [type: 'mgnl:resource', props: ['jcr:data': 'new'.bytes, 'jcr:mimeType': 'image/png']])")
    * match call("publishByLocale('pblitems', 'ITEM', ['fr'])").outcome == 'PUBLISHED'
    * match online().children !contains 'photo'
    * call("publishByLocale('pblitems', 'ITEM', ['en'])")
    * match online().children contains 'photo'

  Scenario: a strong reference to a node published without a version
    * def target = '/target-' + id
    * mgnl('author', "create('pblitems', '" + target + "', [type: 'pbld:item', props: [title: 'Target']])")
    * mgnl('author', "stockPublishUnversioned('pblitems', '" + target + "')")
    * call("reference('pblitems', 'ITEM', 'related', '" + target + "')")
    * match call("publishByLocale('pblitems', 'ITEM', ['en', 'fr'])").outcome == 'PUBLISHED'
    * match online().values.related == '#string'

  Scenario: two publications by locale of the same node at the same moment: one after the other, both online
    * call("publishByLocale('pblitems', 'ITEM', ['en'])")
    * call("edit('pblitems', 'ITEM', [title_fr: 'T fr 2', title_de: 'T de 2'])")
    * def results = call("parallel('pblitems', 'ITEM', ['fr'], ['de'])")
    * match each results contains { outcome: 'PUBLISHED' }
    * match online().values contains { title_fr: 'T fr 2', title_de: 'T de 2' }

  Scenario: refusals: a locale of no site, nothing picked, a first publication without the default, unpublish of a node never published
    * match call("publishByLocale('pblitems', 'ITEM', ['xx'])").refused contains 'xx'
    * match call("publishByLocale('pblitems', 'ITEM', [])").refused == '#string'
    * match call("publishByLocale('pblitems', 'ITEM', ['fr'])").refused contains '(en)'
    * match call("unpublishByLocale('pblitems', 'ITEM', ['fr'])").refused contains 'not published'
    * match online().exists == false

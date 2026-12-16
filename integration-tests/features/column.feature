@column
Feature: The column "Language status": what a row shows, where it comes from, and that reading it never writes the node

  # columnRead(workspace, path, node types of the app) is what the column asks for a row (LocaleColumnService.read):
  #   applies    false = empty cell (publication by locale does not apply to the node)
  #   statuses   locale -> status; order = the locales in the order of the marks (the site's, the default first)
  #   source     CACHE, STAMP (the stamp on the node, while exact), NEVER_PUBLISHED (the short cut), EXACT_CHECK
  #   exact      the statuses of the exact check (NodeStatusService), to compare
  #   untouched  the node's publication data, modification date, stamp and versions are the same after the read
  # Every scenario empties the cache first, so "source" tells the path taken. Site locales of the demo: en (default), fr,
  # de, de_CH, it.

  Background:
    * def id = java.util.UUID.randomUUID().toString().substring(0, 8)
    # Inside a folder and a parent page of their own, which no browser has open: an AdminCentral session reads again
    # the rows it shows when their node changes, and that read would fill the cache before the scenario's own
    * def folder = '/col-' + id
    * def item = folder + '/item'
    * def parent = '/col-p-' + id
    * def page = parent + '/page'
    * def call = function(s) { return mgnl('author', s.replace(/ITEM/g, item).replace(/PAGE/g, page)) }
    * def read = function() { return call("columnRead('pblitems', 'ITEM', ['pbld:item'])") }
    * def readPage = function(p) { return mgnl('author', "columnRead('website', '" + (p || page) + "', ['mgnl:page'])") }
    * def ALL = function(status) { return { en: status, fr: status, de: status, de_CH: status, it: status } }
    * mgnl('author', "folder('pblitems', '" + folder + "')")
    * mgnl('author', "create('website', '" + parent + "', [type: 'mgnl:page', props: ['mgnl:template': 'publish-by-locale-demo:pages/basic', title: 'Parent']])")
    * mgnl('author', "stockPublish('website', '" + parent + "')")
    * mgnl('author', 'columnCache(true)')

  Scenario: a publication by locale: its stamp answers without a merge, then the cache; every later publication or unpublication by locale shows at the next read
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("publishByLocale('pblitems', 'ITEM', ['en', 'fr'])")
    * def first = read()
    * match first contains { applies: true, source: 'STAMP', untouched: true }
    * match first.statuses == { en: 'PUBLISHED', fr: 'PUBLISHED', de: 'NOT_PUBLISHED', de_CH: 'NOT_PUBLISHED', it: 'NOT_PUBLISHED' }
    * match first.statuses == first.exact
    * match first.order == ['en', 'fr', 'de', 'de_CH', 'it']
    * match read() contains { source: 'CACHE', statuses: '#(first.statuses)', untouched: true }
    # without the cache (as after a restart): the stamp again
    * mgnl('author', 'columnCache(true)')
    * match read() contains { source: 'STAMP', statuses: '#(first.statuses)' }
    * call("publishByLocale('pblitems', 'ITEM', ['de'])")
    * def published = read()
    * match published contains { source: 'STAMP', untouched: true }
    * match published.statuses == { en: 'PUBLISHED', fr: 'PUBLISHED', de: 'PUBLISHED', de_CH: 'NOT_PUBLISHED', it: 'NOT_PUBLISHED' }
    * match published.statuses == published.exact
    * call("unpublishByLocale('pblitems', 'ITEM', ['fr'])")
    * def withdrawn = read()
    * match withdrawn contains { source: 'STAMP', untouched: true }
    * match withdrawn.statuses == { en: 'PUBLISHED', fr: 'NOT_PUBLISHED', de: 'PUBLISHED', de_CH: 'NOT_PUBLISHED', it: 'NOT_PUBLISHED' }
    * match withdrawn.statuses == withdrawn.exact
    # nothing behind (the node is green): the stamp is exact too
    * call("publishByLocale('pblitems', 'ITEM', ['fr', 'de_CH', 'it'])")
    * def complete = read()
    * match complete contains { source: 'STAMP', untouched: true, statuses: '#(ALL("PUBLISHED"))' }
    * match complete.exact == ALL('PUBLISHED')

  Scenario: edited after a publication by locale: the exact check answers and is cached until the next change, also a change inside the node
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("publishByLocale('pblitems', 'ITEM', ['en', 'fr', 'de'])")
    * match read().source == 'STAMP'
    * call("edit('pblitems', 'ITEM', [title_fr: 'T fr 2'])")
    * def edited = read()
    * match edited contains { source: 'EXACT_CHECK', untouched: true }
    * match edited.statuses == { en: 'PUBLISHED', fr: 'MODIFIED', de: 'PUBLISHED', de_CH: 'NOT_PUBLISHED', it: 'NOT_PUBLISHED' }
    * match edited.statuses == edited.exact
    * match read() contains { source: 'CACHE', statuses: '#(edited.statuses)' }
    # a node inside the item edited through Magnolia's session, as the forms do: the item's modification date changes
    * def before = call("content('pblitems', 'ITEM')").lastModified
    * call("edit('pblitems', 'ITEM/links/links0', [label: 'L0 changed'])")
    * match call("content('pblitems', 'ITEM')").lastModified != before
    * def inner = read()
    * match inner contains { source: 'EXACT_CHECK', untouched: true }
    * match inner.statuses == { en: 'MODIFIED', fr: 'MODIFIED', de: 'PUBLISHED', de_CH: 'NOT_PUBLISHED', it: 'NOT_PUBLISHED' }
    * match inner.statuses == inner.exact
    # both edits taken back by hand: the content is the published one again, computed again for the new date
    * call("edit('pblitems', 'ITEM', [title_fr: 'T fr'])")
    * call("edit('pblitems', 'ITEM/links/links0', [label: 'L0'])")
    * def back = read()
    * match back contains { source: 'EXACT_CHECK', statuses: { en: 'PUBLISHED', fr: 'PUBLISHED', de: 'PUBLISHED', de_CH: 'NOT_PUBLISHED', it: 'NOT_PUBLISHED' } }

  Scenario: never published: not published everywhere by the short cut, nothing stored; also after Magnolia's Unpublish, and for a node that carries another node's publication data
    * call("create('pblitems', 'ITEM', sampleItem())")
    * def never = read()
    * match never contains { applies: true, source: 'NEVER_PUBLISHED', untouched: true, statuses: '#(ALL("NOT_PUBLISHED"))' }
    * match never.exact == never.statuses
    * match read().source == 'NEVER_PUBLISHED'
    * match mgnl('author', 'columnCache()').size == 0
    # Magnolia's Publish, then its Unpublish: no published version, status "not published"
    * call("stockPublish('pblitems', 'ITEM')")
    * match read().statuses == ALL('PUBLISHED')
    * call("stockUnpublish('pblitems', 'ITEM')")
    * def unpublished = read()
    * match unpublished contains { source: 'NEVER_PUBLISHED', untouched: true, statuses: '#(ALL("NOT_PUBLISHED"))' }
    * match unpublished.exact == unpublished.statuses
    # as a new live copy: the publication data and the stamp of another node, not its status
    * def master = folder + '/master'
    * mgnl('author', "create('pblitems', '" + master + "', sampleItem())")
    * mgnl('author', "stockPublish('pblitems', '" + master + "')")
    * mgnl('author', "unpublishByLocale('pblitems', '" + master + "', ['de'])")
    * def copy = folder + '/copy'
    * mgnl('author', "create('pblitems', '" + copy + "', sampleItem())")
    * mgnl('author', "copyPublicationData('pblitems', '" + master + "', '" + copy + "')")
    * def row = mgnl('author', "columnRead('pblitems', '" + copy + "', ['pbld:item'])")
    * match row contains { applies: true, source: 'NEVER_PUBLISHED', untouched: true, statuses: '#(ALL("NOT_PUBLISHED"))' }
    * match row.exact == row.statuses

  Scenario: Magnolia's Publish: every locale published; an edit, also of a page's component, shows its locale; Publish without a version: every locale published
    * call("create('website', 'PAGE', samplePage())")
    * call("stockPublish('website', 'PAGE')")
    * def green = readPage()
    * match green contains { applies: true, source: 'EXACT_CHECK', untouched: true, statuses: '#(ALL("PUBLISHED"))' }
    * match green.exact == green.statuses
    * match readPage().source == 'CACHE'
    # a component edited, through Magnolia's session as the page editor does: the page's date changes
    * call("edit('website', 'PAGE/main/0', [headline_fr: 'H0 fr 2'])")
    * def edited = readPage()
    * match edited contains { source: 'EXACT_CHECK', untouched: true }
    * match edited.statuses == { en: 'PUBLISHED', fr: 'MODIFIED', de: 'PUBLISHED', de_CH: 'PUBLISHED', it: 'PUBLISHED' }
    * match edited.statuses == edited.exact
    # the sub-page is a row of its own: not published with its parent
    * match readPage(page + '/sub-page') contains { source: 'NEVER_PUBLISHED', statuses: '#(ALL("NOT_PUBLISHED"))' }
    # Magnolia's Publish again: a new published version, the entry of the edited page is not used
    * call("stockPublish('website', 'PAGE')")
    * match readPage() contains { source: 'EXACT_CHECK', statuses: '#(ALL("PUBLISHED"))' }
    # "Publish incl. subpages" (no version): the author is what is online
    * call("edit('website', 'PAGE', [title_it: 'T it'])")
    * match readPage().statuses contains { it: 'MODIFIED' }
    * call("stockPublishUnversioned('website', 'PAGE')")
    * def unversioned = readPage()
    * match unversioned contains { source: 'EXACT_CHECK', untouched: true, statuses: '#(ALL("PUBLISHED"))' }
    * match unversioned.exact == unversioned.statuses

  Scenario: empty cell: a node type the app is not configured for, a folder, an area or a component, an excluded type, a node marked as deleted
    * def lm = 'pblcolx' + id
    * def excludedAre = function(types) { return poll(function() { return JSON.stringify(mgnl('author', 'moduleConfig()').excludedNodeTypes) == JSON.stringify(types); }, 60) }
    * configure afterScenario = function() { lightDelete(lm); excludedAre([]) }
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("publishByLocale('pblitems', 'ITEM', ['en', 'fr'])")
    * match read().applies == true
    * match call("columnRead('pblitems', 'ITEM', ['mgnl:page'])") contains { applies: false, untouched: true }
    # a supertype of the node's type counts, as for the availability of the actions
    * match call("columnRead('pblitems', 'ITEM', ['mgnl:content'])").applies == true
    * match mgnl('author', "columnRead('pblitems', '" + folder + "', ['pbld:item'])") contains { applies: false, untouched: true }
    * call("create('website', 'PAGE', samplePage())")
    * match readPage(page + '/main').applies == false
    * match readPage(page + '/main/0').applies == false
    # excludedNodeTypes (module config), here a mixin of the node: the rule comes and goes with a decoration, no restart
    * match call("addMixin('pblitems', 'ITEM', 'mix:language')").mixins contains 'mix:language'
    * lightFile(lm + '/decorations/publish-by-locale/config.yaml', 'excludedNodeTypes: [mix:language]\n')
    * assert excludedAre(['mix:language'])
    * match read() contains { applies: false, untouched: true }
    * lightDelete(lm)
    * assert excludedAre([])
    * match read() contains { applies: true, statuses: { en: 'PUBLISHED', fr: 'PUBLISHED', de: 'NOT_PUBLISHED', de_CH: 'NOT_PUBLISHED', it: 'NOT_PUBLISHED' } }
    # marked as deleted (Magnolia's Delete before "Publish deletion")
    * call("addMixin('pblitems', 'ITEM', 'mgnl:deleted')")
    * match read().applies == false

  Scenario: the site's locales change: one locale left, an empty cell; a new locale, the stamp and the cache entry of the old locales are not used; back, the stamp counts again
    * configure afterScenario = function() { changeSiteLocales([], []) }
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("publishByLocale('pblitems', 'ITEM', ['en', 'fr'])")
    * def five = read()
    * match five.source == 'STAMP'
    * match read().source == 'CACHE'
    * match changeSiteLocales(['fr', 'de', 'de_CH', 'it'], []) == ['en']
    * match read() contains { applies: false, untouched: true }
    * match changeSiteLocales([], ['es']) == ['en', 'fr', 'de', 'de_CH', 'it', 'es']
    * def six = read()
    * match six contains { source: 'EXACT_CHECK', untouched: true }
    * match six.order == ['en', 'fr', 'de', 'de_CH', 'it', 'es']
    * match six.statuses == six.exact
    * match six.statuses contains { en: 'PUBLISHED', fr: 'PUBLISHED', de: 'NOT_PUBLISHED' }
    * match changeSiteLocales([], []) == ['en', 'fr', 'de', 'de_CH', 'it']
    * match read() contains { source: 'STAMP', statuses: '#(five.statuses)', untouched: true }

  Scenario: an ancestor renamed: the cache entry of a page under it is not used, the exact check finds the page moved
    * def top = parent + '/top'
    * def child = top + '/child'
    * mgnl('author', "create('website', '" + top + "', [type: 'mgnl:page', props: ['mgnl:template': 'publish-by-locale-demo:pages/basic', title: 'Top'], children: [child: [type: 'mgnl:page', props: ['mgnl:template': 'publish-by-locale-demo:pages/basic', title: 'Child', title_fr: 'Child fr']]]])")
    * mgnl('author', "stockPublish('website', '" + top + "')")
    * mgnl('author', "stockPublish('website', '" + child + "')")
    * match readPage(child) contains { source: 'EXACT_CHECK', statuses: '#(ALL("PUBLISHED"))' }
    * match readPage(child).source == 'CACHE'
    * def moved = mgnl('author', "rename('website', '" + top + "', 'top-renamed')").path + '/child'
    * def now = readPage(moved)
    * match now contains { source: 'EXACT_CHECK', untouched: true, statuses: '#(ALL("MODIFIED"))' }
    * match now.exact == now.statuses

  Scenario: stateCache.maxIdleDays is 14; set to 0 by a decoration of the module config nothing is kept, without a restart
    * def lm = 'pblcolc' + id
    * def idleIs = function(days) { return poll(function() { return mgnl('author', 'moduleConfig()').maxIdleDays == days; }, 60) }
    * configure afterScenario = function() { lightDelete(lm); idleIs(14) }
    * match mgnl('author', 'moduleConfig()').maxIdleDays == 14
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("stockPublish('pblitems', 'ITEM')")
    * match read().source == 'EXACT_CHECK'
    * match read().source == 'CACHE'
    * lightFile(lm + '/decorations/publish-by-locale/config.yaml', 'stateCache:\n  maxIdleDays: 0\n')
    * assert idleIs(0)
    # the rest of the config is still there
    * match mgnl('author', 'activation()').applied contains { items: '#notnull', 'pages-app': '#notnull' }
    * match read() contains { source: 'EXACT_CHECK', statuses: '#(ALL("PUBLISHED"))' }
    * match read().source == 'EXACT_CHECK'
    * match mgnl('author', 'columnCache()').size == 0
    * lightDelete(lm)
    * assert idleIs(14)
    * match read().source == 'EXACT_CHECK'
    * match read().source == 'CACHE'

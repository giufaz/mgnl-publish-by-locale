@delivery
Feature: Delivery on the public instance: a locale that is not published is not presented

  # Anonymous GET requests (delivery() in karate-config.js) to the demo's endpoints items (pblitems), pages (the Pages
  # endpoint, which generates areas) and pagetree (website, components too, sub-pages nested). Single reads and @nodes carry
  # a "nocache" parameter: the public's cache keys a response by URI and parameters, not by Accept-Language.
  # Site locales of the demo: en (default), fr, de, de_CH, it.

  Background:
    * def id = java.util.UUID.randomUUID().toString().substring(0, 8)
    * def item = '/dlv-' + id
    * def call = function(s) { return mgnl('author', s.replace(/ITEM/g, item)) }
    * def items = publicInstance + '/.rest/delivery/items'
    * def pages = publicInstance + '/.rest/delivery/pages'
    * def pagetree = publicInstance + '/.rest/delivery/pagetree'
    * def fetch = function(url, lang, headers) { var p = { nocache: id + '-' + java.lang.System.nanoTime() }; if (lang) p.lang = lang; return delivery(url, p, headers) }
    * def names = function(list) { return karate.map(list, function(x) { return x['@name'] }) }
    * def firstPublication = function(path, locales) { call("create('pblitems', '" + path + "', sampleItem())"); return call("publishByLocale('pblitems', '" + path + "', " + locales + ")") }

  Scenario: a locale not published answers 404 with no fallback; published locales and the default are served
    * firstPublication(item, "['en', 'fr']")
    * def de = fetch(items + item, 'de')
    * match de.status == 404
    # the same answer as a node that does not exist
    * match de.body == { error: { code: 'pathNotFound', message: '#("Node " + item + " not found")' } }
    * match fetch(items + item, null, { 'Accept-Language': 'de-DE,de;q=0.9' }).status == 404
    * def fr = fetch(items + item, 'fr')
    * match fr.status == 200
    * match fr.body.title == 'T fr'
    * match fetch(items + item, null, { 'Accept-Language': 'fr' }).body.title == 'T fr'
    # no preference: the site's default, never hidden while the node is published; an unknown locale ends on it too
    * match fetch(items + item, null).body.title == 'T'
    * match fetch(items + item, 'es').body.title == 'T'
    # the stamp never shows in a response
    * match karate.toString(fr.body) !contains 'notPublished'

  Scenario: a node not published in the locale is left out of the @nodes list of its parent
    * def f = '/dlvf-' + id
    * call("folder('pblitems', '" + f + "')")
    * call("create('pblitems', '" + f + "/a', sampleItem())")
    * call("stockPublish('pblitems', '" + f + "/a')")
    * firstPublication(f + '/b', "['en', 'fr']")
    * call("create('pblitems', '" + f + "/c', sampleItem())")
    * call("stockPublish('pblitems', '" + f + "/c')")
    * match names(fetch(items + f + '@nodes', 'de').body) == ['a', 'c']
    * match names(fetch(items + f + '@nodes', null, { 'Accept-Language': 'de' }).body) == ['a', 'c']
    * match names(fetch(items + f + '@nodes', 'fr').body) == ['a', 'b', 'c']
    * match names(fetch(items + f + '@nodes', null).body) == ['a', 'b', 'c']

  Scenario: query results (filters, q, paging): the node is left out; total, offset and limit count what is left
    * def f = '/dlvq-' + id
    * def code = 'Q' + id
    * call("folder('pblitems', '" + f + "')")
    * call("create('pblitems', '" + f + "/a', sampleItem())")
    * call("edit('pblitems', '" + f + "/a', [code: '" + code + "'])")
    * call("stockPublish('pblitems', '" + f + "/a')")
    * call("create('pblitems', '" + f + "/b', sampleItem())")
    * call("edit('pblitems', '" + f + "/b', [code: '" + code + "'])")
    * call("publishByLocale('pblitems', '" + f + "/b', ['en', 'fr'])")
    * call("create('pblitems', '" + f + "/c', sampleItem())")
    * call("edit('pblitems', '" + f + "/c', [code: '" + code + "'])")
    * call("stockPublish('pblitems', '" + f + "/c')")
    * def de = delivery(items, { lang: 'de', code: code })
    * match de.body contains { total: 2, offset: 0, limit: 10 }
    * match names(de.body.results) == ['a', 'c']
    * match delivery(items, { lang: 'fr', code: code }).body.total == 3
    # paging applies to what is left
    * def page2 = delivery(items, { lang: 'de', code: code, limit: 1, offset: 1 })
    * match page2.body contains { total: 2, offset: 1, limit: 1 }
    * match names(page2.body.results) == ['c']
    * match names(delivery(items, { lang: 'de', q: code }).body.results) contains only ['a', 'c']
    * match delivery(items, { code: code }, { 'Accept-Language': 'de' }).body.total == 2
    * match delivery(items, { code: code }).body.total == 3

  Scenario: no ancestor check: a sub-page of a hidden page is served; a component of the hidden page, by its own path, too (known limit)
    * def page = '/dlvp-' + id
    * call("create('website', '" + page + "', samplePage())")
    * call("stockPublish('website', '" + page + "')")
    * call("stockPublish('website', '" + page + "/sub-page')")
    * call("unpublishByLocale('website', '" + page + "', ['de'])")
    * match fetch(pages + page, 'de').status == 404
    * match fetch(pages + page, 'fr').status == 200
    * match fetch(pages + page + '/sub-page', 'de').status == 200
    * def component = fetch(pagetree + page + '/main/0', 'de')
    * match component.status == 200
    * match component.body.headline == 'H0 de'

  Scenario: sub-pages listed by @nodes and nested in a read of the parent follow their own stamp
    * def page = '/dlvn-' + id
    * call("create('website', '" + page + "', samplePage())")
    * call("stockPublish('website', '" + page + "')")
    * call("stockPublish('website', '" + page + "/sub-page')")
    * call("unpublishByLocale('website', '" + page + "/sub-page', ['de'])")
    * match names(fetch(pages + page + '@nodes', 'de').body) !contains 'sub-page'
    * match names(fetch(pages + page + '@nodes', 'fr').body) contains 'sub-page'
    * def de = fetch(pagetree + page, 'de')
    * match de.status == 200
    * match de.body['@nodes'] !contains 'sub-page'
    * match de.body['sub-page'] == '#notpresent'
    * match fetch(pagetree + page, 'fr').body['sub-page']['@name'] == 'sub-page'

  Scenario: de and de_CH are independent locales, with no fallback from one to the other
    * firstPublication(item, "['en', 'de_CH']")
    * match fetch(items + item, 'de').status == 404
    * match fetch(items + item, 'de_CH').body.title == 'T ch'
    * match fetch(items + item, 'de-CH').body.title == 'T ch'
    * match fetch(items + item, null, { 'Accept-Language': 'de-CH' }).status == 200
    * def other = item + '-de'
    * firstPublication(other, "['en', 'de']")
    * match fetch(items + other, 'de').body.title == 'T de'
    * match fetch(items + other, 'de_CH').status == 404

  Scenario: a stamp not written for the node it is on is ignored; on the author nothing is hidden
    * firstPublication(item, "['en', 'fr']")
    * match fetch(items + item, 'de').status == 404
    # the author carries the same stamp, but not its modification date
    * match call("content('pblitems', 'ITEM')").notPublished == []
    * match delivery(author + '/.rest/delivery/items' + item, { lang: 'de', nocache: id }).status == 200
    # something else changes the public node: its modification date is no longer the stamp's
    * mgnl('public', "edit('pblitems', '" + item + "', [note: 'changed on the public'])")
    * match mgnl('public', "content('pblitems', '" + item + "')").notPublished == []
    * match fetch(items + item, 'de').body.title == 'T'

  Scenario: lang=all is served as out of the box: every value on the public, also of the locales not published
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("stockPublish('pblitems', 'ITEM')")
    * call("unpublishByLocale('pblitems', 'ITEM', ['de'])")
    * match fetch(items + item, 'de').status == 404
    * def all = fetch(items + item, 'all')
    * match all.status == 200
    * match all.body contains { title: 'T', title_fr: 'T fr', title_de: 'T de', title_it: 'T it' }
    * match all.body.links.links0 contains { label: 'L0', label_fr: 'L0 fr' }

  Scenario: the area the Pages endpoint generates on the public does not void the stamp
    * def page = '/dlva-' + id
    * call("create('website', '" + page + "', [type: 'mgnl:page', props: ['mgnl:template': 'publish-by-locale-demo:pages/basic', title: 'P', title_fr: 'P fr', title_de: 'P de']])")
    * call("publishByLocale('website', '" + page + "', ['en', 'fr'])")
    * def before = mgnl('public', "content('website', '" + page + "')")
    * match before.children == []
    * match fetch(pages + page, 'de').status == 404
    * def fr = fetch(pages + page, 'fr')
    * match fr.body.title == 'P fr'
    * match fr.body.main['@nodeType'] == 'mgnl:area'
    # the endpoint created "main" on the public node without changing its modification date: still hidden
    * def after = mgnl('public', "content('website', '" + page + "')")
    * match after.children == ['main']
    * match after.lastModified == before.lastModified
    * match fetch(pages + page, 'de').status == 404

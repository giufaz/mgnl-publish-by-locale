@writing
Feature: Writing the merged version: it holds exactly what the merge decided, and the node itself is not touched

  # The published version is made with Magnolia's VersionManager; writeMerged (lib.groovy) merges the node with it for the
  # given locales and writes the result as a new version. Site locales of the demo: en (default), fr, de, de_CH, it.

  Background:
    * def id = java.util.UUID.randomUUID().toString().substring(0, 8)
    * def item = '/item-' + id
    * def page = '/page-' + id
    * def call = function(s) { return mgnl('author', s.replace(/ITEM/g, item).replace(/PAGE/g, page)) }

  Scenario: an item, French only: French from the node, the other locales and the shared values as published
    * call("create('pblitems', 'ITEM', sampleItem())")
    * def published = call("addVersion('pblitems', 'ITEM')").name
    * call("edit('pblitems', 'ITEM', [title_fr: 'T fr 2', title_de: 'T de 2', tags: ['a', 'c']])")
    * call("edit('pblitems', 'ITEM/links/links0', [label_fr: 'L0 fr 2'])")
    * call("create('pblitems', 'ITEM/photo', [type: 'mgnl:resource', props: ['jcr:data': 'new'.bytes, 'jcr:mimeType': 'image/png']])")
    * def w = call("writeMerged('pblitems', 'ITEM', '" + published + "', ['fr'])")
    * match call("versionBranch('pblitems', 'ITEM', '" + w.name + "')") == w.merged
    * def v = call("versionBranch('pblitems', 'ITEM', '" + w.name + "')")
    * match v.leaves.title_fr.fingerprint == 'String:6:T fr 2'
    * match v.leaves.title_de.fingerprint == 'String:4:T de'
    * match v.leaves.tags.fingerprint == call("versionBranch('pblitems', 'ITEM', '" + published + "')").leaves.tags.fingerprint
    # a new binary belongs to the default locale: not written with French alone
    * match v.leaves.photo == '#notpresent'
    * match v.branches[0].branches[0].leaves.label_fr.fingerprint == 'String:7:L0 fr 2'
    * match call("versionState('pblitems', 'ITEM', '" + w.name + "')").state == '{"test":1}'
    # the node keeps its own content
    * match call("branch('pblitems', 'ITEM')").leaves.title_de.fingerprint == 'String:6:T de 2'

  Scenario: a page with new, removed and moved branches, French only: the branches of the node, the leaves by locale, the order kept
    * call("create('website', 'PAGE', samplePage())")
    * def published = call("addVersion('website', 'PAGE')").name
    * call("create('website', 'PAGE/main/2', [type: 'mgnl:component', props: [headline: 'H2', headline_fr: 'H2 fr']])")
    * call("remove('website', 'PAGE/main/1')")
    * call("create('website', 'PAGE/side', [type: 'mgnl:area'])")
    * call("move('website', 'PAGE/main/0', 'PAGE/side/0')")
    * call("edit('website', 'PAGE/side/0', [headline_fr: 'H0 fr 2', headline_de: 'H0 de 2'])")
    * def w = call("writeMerged('website', 'PAGE', '" + published + "', ['fr'])")
    * match call("versionBranch('website', 'PAGE', '" + w.name + "')") == w.merged
    * def v = call("versionBranch('website', 'PAGE', '" + w.name + "')")
    * match v.branches[*].name == ['main', 'side']
    * match v.branches[0].branches[*].name == ['2']
    # the moved block keeps the German that is online
    * match v.branches[1].branches[0].leaves.headline_de.fingerprint == 'String:5:H0 de'
    * match v.branches[1].branches[0].leaves.headline_fr.fingerprint == 'String:7:H0 fr 2'
    # children in the node's order; the sub-page is published on its own
    * match call("childNames('website', 'PAGE', '" + w.name + "')") == ['main', 'address_fr', 'photo', 'side']

  Scenario: a node never versioned: one version in its history, the merged one
    * call("create('pblitems', 'ITEM', sampleItem())")
    * def w = call("writeMerged('pblitems', 'ITEM', null, ['en', 'fr'])")
    * match call("versionNames('pblitems', 'ITEM')") == ['#(w.name)']
    * def v = call("versionBranch('pblitems', 'ITEM', '" + w.name + "')")
    * match v == w.merged
    * match karate.keysOf(v.leaves) contains only ['title', 'title_fr', 'tags', 'file']

  Scenario: a strong reference to a node that is not in the version store: the target is copied there first
    * def target = '/target-' + id
    * call("create('pblitems', '" + target + "', [type: 'pbld:item', props: [title: 'Target']])")
    * match call("inVersionStore('pblitems', '" + target + "')").found == false
    * call("create('pblitems', 'ITEM', sampleItem())")
    * call("reference('pblitems', 'ITEM', 'related', '" + target + "')")
    * call("reference('pblitems', 'ITEM/links/links0', 'ref', '" + target + "')")
    * def w = call("writeMerged('pblitems', 'ITEM', null, ['en'])")
    * match call("inVersionStore('pblitems', '" + target + "')").found == true
    * match call("versionBranch('pblitems', 'ITEM', '" + w.name + "')") == w.merged

  Scenario: a published version written again, nothing taken from the node (the shape of an unpublication by locale)
    * call("create('website', 'PAGE', samplePage())")
    * def published = call("addVersion('website', 'PAGE')").name
    * call("edit('website', 'PAGE', [title_fr: 'T fr 2'])")
    * def w = call("writeAgain('website', 'PAGE', '" + published + "')")
    * match call("versionBranch('website', 'PAGE', '" + w.name + "')") == call("versionBranch('website', 'PAGE', '" + published + "')")

  Scenario: the stamp written in a version describes that version, and the node until it is edited
    * call("create('pblitems', 'ITEM', sampleItem())")
    * def w = call("writeStamped('pblitems', 'ITEM', ['en', 'fr'])")
    * match w.statuses == { en: 'PUBLISHED', fr: 'PUBLISHED', de: 'NOT_PUBLISHED', de_CH: 'NOT_PUBLISHED', it: 'NOT_PUBLISHED' }
    * match w.describesVersion == true
    * match w.describesNode == true
    * call("edit('pblitems', 'ITEM', [title_fr: 'T fr 2'])")
    * match call("describesNode('pblitems', 'ITEM', '" + w.name + "')").describes == false

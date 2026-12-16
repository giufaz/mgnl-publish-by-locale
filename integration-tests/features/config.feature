@config
Feature: Module config: the apps it names get the two actions and the column, and every change applies at runtime

  # The demo's config turns the module on for "items" and "pages-app". Each scenario writes apps of its own on the demo
  # items (a content-types app, hand-written apps from config/) and a config decoration of its own in a light module on
  # the author, then reads the app as the registry serves it (appState) and the module's view (activation: the apps
  # applied, the decorators in Magnolia's chain, the decorations done). Nothing is restarted; the light module is removed
  # after the scenario. Names are random: the scenarios do not need a clean instance.

  Background:
    * def id = java.util.UUID.randomUUID().toString().substring(0, 8)
    * def lm = 'pblcfg' + id
    * def ct = 'cfgct' + id
    * def hand = 'cfghand' + id
    * def plain = 'cfgplain' + id
    * def diag = function() { return mgnl('author', 'activation()') }
    * def app = function(name) { return mgnl('author', "appState('" + name + "')") }
    * def yaml = function(file, label) { return karate.readAsString('config/' + file).replace('LABEL', label) }
    * def ctApp = function(name, label) { lightFile(lm + '/apps/' + name + '.yaml', '!content-type:item\nname: ' + name + '\nlabel: ' + label + '\n') }
    * def handApp = function(name, label) { lightFile(lm + '/apps/' + name + '.yaml', yaml('hand-app.yaml', label)) }
    * def plainApp = function(name, label) { lightFile(lm + '/apps/' + name + '.yaml', yaml('no-publication-app.yaml', label)) }
    * def config = function(text) { lightFile(lm + '/decorations/publish-by-locale/config.yaml', text) }
    * def enable = function(name, types) { config('apps:\n  ' + name + ':\n    nodeTypes: [' + types + ']\n') }
    * def same = function(a, b) { return JSON.stringify(a) == JSON.stringify(b) }
    # waits until the module has applied exactly these node types to the app (null: the app is not applied)
    * def applied = function(name, types) { return poll(function() { var now = diag().applied[name]; return types == null ? now == null : same(now, types); }, 60) }
    * def registered = function(name) { return poll(function() { return app(name).exists; }, 60) }
    * def served = function(name, condition) { return poll(function() { var state = app(name); return state.exists && state.valid && condition(state); }, 60) }
    * def hasActions = function(state) { return state.subApps.browser.actions.indexOf('publishByLocale') >= 0 }
    * def ours = function(state) { return karate.filter(state.decorators, function(d) { return d.indexOf('Java decorator of publish-by-locale') == 0 }) }
    * def activation = ['activate', 'activateRecursive', 'deactivate', 'publishByLocale', 'unpublishByLocale']
    * def stockActivation = ['activate', 'activateRecursive', 'deactivate']
    * def before = diag()
    * configure afterScenario =
      """
      function() {
        lightDelete(lm);
        mgnl('author', 'restoreApps()');
        poll(function() {
          var now = mgnl('author', 'activation()').applied;
          return now.items != null && now['pages-app'] != null && karate.keysOf(now).filter(function(k) { return k.indexOf(id) >= 0; }).length == 0;
        }, 60);
      }
      """

  Scenario: only the apps of the config have the actions and the column; an empty config takes them away, the config back brings them back
    * match before.applied contains { items: ['pbld:item'], 'pages-app': ['mgnl:page'] }
    * match before.error == '#notpresent'
    * match before.ownDecorators contains ['Java decorator of publish-by-locale for app items [pbld:item]', 'Java decorator of publish-by-locale for app pages-app [mgnl:page]']
    * match before.ownDecorators == '#[' + karate.sizeOf(before.applied) + ']'
    * def withActions = mgnl('author', 'appsWithActions()')
    * match withActions contains ['items', 'pages-app']
    * match karate.keysOf(before.applied) contains withActions
    # Pages app: after Publish, Publish incl. subpages and Unpublish; the section of deleted pages is left alone
    * def pages = app('pages-app')
    * match pages.subApps.browser.sections.crud.publish == ['publish', 'publishRecursive', 'unpublish', 'publishByLocale', 'unpublishByLocale']
    * match pages.subApps.browser.sections.pageDelete.publish == ['deletePermanently', 'restorePreviousVersion', 'publishRecursive', 'unpublish']
    * match pages.subApps.browser contains { publishActions: 1, publishButtons: 1, unpublishButtons: 1 }
    * match pages.bean.browser contains { publishNodeTypes: ['mgnl:page'], publishRules: ['JcrIsDeletedRuleDefinition', 'JcrPublishableRuleDefinition', 'SiteLanguagesRuleDefinition'] }
    # only the browser has actions of the module, not the page editor
    * match karate.keysOf(pages.subApps) == ['browser']
    # the column, once, right after Magnolia's status column
    * def itemColumns = mgnl('author', "appColumns('items')").browser.tree
    * match itemColumns.columns == ['name', 'jcrPublishingStatus', 'publishByLocaleStatus', 'mgnl:lastModified']
    * match itemColumns.ours == { name: 'publishByLocaleStatus', label: 'publish-by-locale.column.label', width: 160.0, sortable: false, nodeTypes: ['pbld:item'] }
    * def pageColumns = mgnl('author', "appColumns('pages-app')").browser.tree
    * match pageColumns.columns == ['jcrName', 'title', 'mgnl:template', 'jcrPublishingStatus', 'publishByLocaleStatus', 'mgnl:lastModified']
    * match pageColumns.ours.nodeTypes == ['mgnl:page']
    # an app on the same content that is not in the config: untouched
    * ctApp(ct, 'Cfg ' + id)
    * assert registered(ct)
    * def other = app(ct)
    * match other.subApps.browser.actions !contains 'publishByLocale'
    * match other.subApps.browser.sections.item.activationActions == stockActivation
    * match ours(other) == []
    * match mgnl('author', "appColumns('" + ct + "')").browser.tree.ours == null
    # an empty config: no app, no decorator of the module, no column
    * mgnl('author', 'applyApps([:])')
    * assert poll(function() { return karate.sizeOf(diag().applied) == 0; }, 60)
    * def empty = diag()
    * match empty.ownDecorators == []
    * match empty.decorators == before.decorators - karate.sizeOf(before.ownDecorators)
    * assert poll(function() { return mgnl('author', 'appsWithActions()').length == 0; }, 30)
    * match app('items').subApps.browser.sections.item.activationActions == stockActivation
    * match app('pages-app').subApps.browser.sections.crud.publish == ['publish', 'publishRecursive', 'unpublish']
    * match mgnl('author', "appColumns('items')").browser.tree.columns == ['name', 'jcrPublishingStatus', 'mgnl:lastModified']
    # the config back: as before
    * mgnl('author', 'restoreApps()')
    * assert applied('items', ['pbld:item'])
    * assert applied('pages-app', ['mgnl:page'])
    * def back = diag()
    * match back.ownDecorators == before.ownDecorators
    * match back.decorators == before.decorators
    * match app('items').subApps.browser.sections.item.activationActions == activation
    * match app('pages-app').subApps.browser.sections.crud.publish == ['publish', 'publishRecursive', 'unpublish', 'publishByLocale', 'unpublishByLocale']
    * match mgnl('author', "appColumns('items')").browser.tree.columns == itemColumns.columns

  Scenario: a content-types app enabled at runtime gets the actions after Magnolia's publish buttons, once; new node types replace its decorator
    * ctApp(ct, 'Cfg ' + id)
    * assert registered(ct)
    * enable(ct, 'pbld:item')
    * assert applied(ct, ['pbld:item'])
    * assert served(ct, hasActions)
    * def state = app(ct)
    * def browser = state.subApps.browser
    * match browser contains { publishActions: 1, unpublishActions: 1, publishButtons: 1, unpublishButtons: 1 }
    * match browser.sections.item.activationActions == activation
    # the folder section is for another node type; the sections of deleted nodes and of the root are as they were
    * match browser.sections.folder.activationActions == stockActivation
    * match browser.sections.deletedItem.activationActions == ['deletePermanently', 'restorePreviousVersion', 'deactivate']
    * match karate.keysOf(browser.sections.root) == ['addActions', 'editActions', 'importExportActions']
    # the definitions (Magnolia writes each rule's name into the raw definition when it builds the bean)
    * match browser.publishByLocale contains { class: 'com.giufaz.magnolia.localepublishing.ui.PublishByLocaleActionDefinition' }
    * match browser.publishByLocale.availability == { writePermissionRequired: true, nodeTypes: ['pbld:item'], rules: { notDeleted: { '$type': 'jcrIsDeletedRule', negate: true, name: 'notDeleted' }, isPublishable: { '$type': 'jcrPublishableRule', name: 'isPublishable' }, siteLanguages: { class: 'com.giufaz.magnolia.localepublishing.ui.SiteLanguagesRuleDefinition', name: 'siteLanguages' } } }
    * match browser.unpublishByLocale.availability.rules.isPublished == { '$type': 'jcrPublishedRule', name: 'isPublished' }
    * match state.bean.browser contains { publishClass: 'com.giufaz.magnolia.localepublishing.ui.PublishByLocaleActionDefinition', publishNodeTypes: ['pbld:item'] }
    * match state.bean.browser.sections.item.activationActions == activation
    # one decorator of the module on the app, one more in the chain
    * def expected = 'Java decorator of publish-by-locale for app ' + ct + ' [pbld:item]'
    * match ours(state) == ['#(expected)']
    * def one = diag()
    * match one.ownDecorators == '#[' + (karate.sizeOf(before.ownDecorators) + 1) + ']'
    * match one.decorators == before.decorators + 1
    * match mgnl('author', 'appsWithActions()') contains ct
    # the node types change: the app's decorator is replaced, still one, nothing twice
    * enable(ct, 'pbld:item, mgnl:folder')
    * assert applied(ct, ['pbld:item', 'mgnl:folder'])
    * assert served(ct, function(s) { return s.bean.browser.publishNodeTypes.length == 2 })
    * def two = app(ct)
    * match two.subApps.browser.unpublishByLocale.availability.nodeTypes == ['pbld:item', 'mgnl:folder']
    * match two.subApps.browser.sections.folder.activationActions == activation
    * match two.subApps.browser contains { publishActions: 1, publishButtons: 2 }
    * def expectedTwo = 'Java decorator of publish-by-locale for app ' + ct + ' [pbld:item, mgnl:folder]'
    * match ours(two) == ['#(expectedTwo)']
    * match diag().decorators == one.decorators
    * match diag().ownDecorators == '#[' + karate.sizeOf(one.ownDecorators) + ']'

  Scenario: hand-written apps: the buttons follow the app's own publish buttons; an app without any gets a group of its own, which follows the node types
    * handApp(hand, 'Hand ' + id)
    * plainApp(plain, 'Plain ' + id)
    * assert registered(hand)
    * assert registered(plain)
    * config('apps:\n  ' + hand + ':\n    nodeTypes: [pbld:item]\n  ' + plain + ':\n    nodeTypes: [pbld:item]\n')
    * assert applied(hand, ['pbld:item'])
    * assert applied(plain, ['pbld:item'])
    * assert served(hand, hasActions)
    * assert served(plain, hasActions)
    # sections, groups and items as lists; publish actions under other names: after the last of them, before the rest
    * def h = app(hand)
    * match h.subApps.browser.actions == ['rename', 'goLive', 'takeDown', 'export', 'publishByLocale', 'unpublishByLocale']
    * match h.subApps.browser.sections.item == { edit: ['rename'], live: ['goLive', 'takeDown', 'publishByLocale', 'unpublishByLocale', 'export'] }
    # no publish button in the folder section: none of the module; the section of deleted items is left alone
    * match h.subApps.browser.sections.folder == { edit: ['rename'] }
    * match h.subApps.browser.sections.deleted == { live: ['takeDown'] }
    * match h.bean.browser.sections.item.live == ['goLive', 'takeDown', 'publishByLocale', 'unpublishByLocale', 'export']
    * match ours(h) == '#[1]'
    # no publication action at all: a group of its own in the sections of the configured node types
    * def p = app(plain)
    * match p.subApps.browser.sections.item == { editActions: ['rename'], exportActions: ['export'], publishByLocaleActions: ['publishByLocale', 'unpublishByLocale'] }
    * match p.subApps.browser.sections.folder == { editActions: ['rename'] }
    * match p.bean.browser.sections.item.publishByLocaleActions == ['publishByLocale', 'unpublishByLocale']
    # node types changed to folders: the group moves to the folder section
    * config('apps:\n  ' + hand + ':\n    nodeTypes: [pbld:item]\n  ' + plain + ':\n    nodeTypes: [mgnl:folder]\n')
    * assert applied(plain, ['mgnl:folder'])
    * assert served(plain, function(s) { return s.subApps.browser.sections.folder.publishByLocaleActions != null })
    * def moved = app(plain)
    * match moved.subApps.browser.sections.item == { editActions: ['rename'], exportActions: ['export'] }
    * match moved.subApps.browser.sections.folder == { editActions: ['rename'], publishByLocaleActions: ['publishByLocale', 'unpublishByLocale'] }

  Scenario: an app disabled in the config, or dropped from it, is as it was
    * ctApp(ct, 'Cfg ' + id)
    * assert registered(ct)
    * def stock = app(ct)
    * enable(ct, 'pbld:item')
    * assert applied(ct, ['pbld:item'])
    * assert served(ct, hasActions)
    # enabled: false
    * config('apps:\n  ' + ct + ':\n    enabled: false\n    nodeTypes: [pbld:item]\n')
    * assert applied(ct, null)
    * assert served(ct, function(s) { return !hasActions(s) })
    * def disabled = app(ct)
    * match disabled.subApps == stock.subApps
    * match disabled.bean == stock.bean
    * match ours(disabled) == []
    * match diag().ownDecorators == before.ownDecorators
    * match diag().decorators == before.decorators
    # enabled again, then dropped: the decoration file is removed
    * config('apps:\n  ' + ct + ':\n    enabled: true\n    nodeTypes: [pbld:item]\n')
    * assert applied(ct, ['pbld:item'])
    * assert served(ct, hasActions)
    * lightDelete(lm + '/decorations')
    * assert applied(ct, null)
    * assert served(ct, function(s) { return !hasActions(s) })
    * match app(ct).subApps == stock.subApps
    * match diag().ownDecorators == before.ownDecorators
    * match diag().decorators == before.decorators

  Scenario: config changes in a row and at once: the last one counts, nothing is added twice, the decorators do not grow
    * ctApp(ct, 'Cfg ' + id)
    * handApp(hand, 'Hand ' + id)
    * assert registered(ct)
    * assert registered(hand)
    * enable(ct, 'pbld:item')
    * assert applied(ct, ['pbld:item'])
    * def one = diag()
    # each change waits until it is applied: node types, a second app in and out, disabled and enabled
    * def changes =
      """
      [
        { text: 'apps:\n  CT:\n    nodeTypes: [pbld:item, mgnl:folder]\n', ct: ['pbld:item', 'mgnl:folder'], hand: null },
        { text: 'apps:\n  CT:\n    nodeTypes: [mgnl:folder]\n  HAND:\n    nodeTypes: [pbld:item]\n', ct: ['mgnl:folder'], hand: ['pbld:item'] },
        { text: 'apps:\n  CT:\n    enabled: false\n    nodeTypes: [mgnl:folder]\n  HAND:\n    nodeTypes: [pbld:item]\n', ct: null, hand: ['pbld:item'] },
        { text: 'apps:\n  HAND:\n    nodeTypes: [pbld:item, mgnl:folder]\n', ct: null, hand: ['pbld:item', 'mgnl:folder'] },
        { text: 'apps:\n  CT:\n    nodeTypes: [pbld:item]\n  HAND:\n    enabled: false\n    nodeTypes: [pbld:item]\n', ct: ['pbld:item'], hand: null },
        { text: 'apps:\n  CT:\n    nodeTypes: [pbld:item]\n', ct: ['pbld:item'], hand: null }
      ]
      """
    * def results = []
    * def run =
      """
      function(change) {
        config(change.text.replace(/CT/g, ct).replace(/HAND/g, hand));
        var ok = applied(ct, change.ct) && applied(hand, change.hand);
        var d = diag();
        var added = (change.ct ? 1 : 0) + (change.hand ? 1 : 0);
        results.push({ ok: ok, own: d.ownDecorators.length == karate.sizeOf(before.ownDecorators) + added, all: d.decorators == before.decorators + added });
      }
      """
    * karate.forEach(changes, run)
    * match results == '#[6]'
    * match each results == { ok: true, own: true, all: true }
    * def end = diag()
    * match end.ownDecorators == one.ownDecorators
    * match end.decorators == one.decorators
    * assert served(ct, hasActions)
    * def state = app(ct)
    * match state.subApps.browser contains { publishActions: 1, unpublishActions: 1, publishButtons: 1, unpublishButtons: 1 }
    * match state.subApps.browser.sections.item.activationActions == activation
    * match ours(state) == '#[1]'
    * match app(hand).subApps.browser.sections.item.live == ['goLive', 'takeDown', 'export']
    # two changes within a second, the app replaced by the other one: only the last counts
    * enable(ct, 'pbld:item')
    * enable(hand, 'pbld:item')
    * assert applied(hand, ['pbld:item'])
    * assert applied(ct, null)
    * assert served(hand, hasActions)
    * match app(ct).subApps.browser.actions !contains 'publishByLocale'
    # disabled and enabled at once: stays on; enabled and dropped at once: ends off
    * config('apps:\n  ' + hand + ':\n    enabled: false\n    nodeTypes: [pbld:item]\n')
    * enable(hand, 'mgnl:folder')
    * assert applied(hand, ['mgnl:folder'])
    * enable(ct, 'pbld:item')
    * lightDelete(lm + '/decorations')
    * assert applied(ct, null)
    * assert applied(hand, null)
    * karate.pause(4000)
    * def off = diag()
    * match off.applied[ct] == '#notpresent'
    * match off.ownDecorators == before.ownDecorators
    * match off.decorators == before.decorators
    * match app(ct).subApps.browser.sections.item.activationActions == stockActivation

  Scenario: the app's own YAML and a light-module decoration of the app change at runtime: the actions stay, once
    * handApp(hand, 'Hand ' + id)
    * assert registered(hand)
    * enable(hand, 'pbld:item')
    * assert applied(hand, ['pbld:item'])
    * assert served(hand, hasActions)
    * def one = diag()
    # the app's file: a new label, a new action and its button in the group of the publish buttons
    * def changed = yaml('hand-app.yaml', 'Changed ' + id).replace('      export:\n        icon: icon-export', '      duplicate:\n        icon: icon-duplicate\n        $type: duplicateNodeAction\n      export:\n        icon: icon-export').replace('                - name: goLive\n', '                - name: duplicate\n                - name: goLive\n')
    * lightFile(lm + '/apps/' + hand + '.yaml', changed)
    * assert served(hand, function(s) { return s.label == 'Changed ' + id })
    * def state = app(hand)
    * match state.subApps.browser.actions == ['rename', 'goLive', 'takeDown', 'duplicate', 'export', 'publishByLocale', 'unpublishByLocale']
    * match state.subApps.browser.sections.item.live == ['duplicate', 'goLive', 'takeDown', 'publishByLocale', 'unpublishByLocale', 'export']
    * match state.subApps.browser contains { publishActions: 1, publishButtons: 1 }
    * match ours(state) == '#[1]'
    * match diag().decorators == one.decorators
    # a decoration of the app in a light module: added, changed, removed
    * def decoration = lm + '/decorations/' + lm + '/apps/' + hand + '.yaml'
    * lightFile(decoration, 'label: Decorated ' + id + '\n')
    * assert served(hand, function(s) { return s.label == 'Decorated ' + id })
    * def decorated = app(hand)
    * match decorated.subApps.browser contains { publishActions: 1, publishButtons: 1 }
    * match decorated.subApps.browser.sections.item.live == state.subApps.browser.sections.item.live
    # the YAML decoration and the module's, both on the app
    * match decorated.decorators == '#[2]'
    * match ours(decorated) == '#[1]'
    * match diag().decorators == one.decorators + 1
    * match diag().ownDecorators == one.ownDecorators
    * lightFile(decoration, 'label: Decorated twice ' + id + '\n')
    * assert served(hand, function(s) { return s.label == 'Decorated twice ' + id })
    * match app(hand).subApps.browser.publishButtons == 1
    * lightDelete(decoration)
    * assert served(hand, function(s) { return s.label == 'Changed ' + id })
    * match app(hand).decorators == '#[1]'
    * match diag().decorators == one.decorators
    # the app's file removed and written again: the actions are back without a config change
    * lightDelete(lm + '/apps/' + hand + '.yaml')
    * assert poll(function() { return !app(hand).exists; }, 60)
    * match diag().applied[hand] == ['pbld:item']
    * handApp(hand, 'Again ' + id)
    * assert served(hand, function(s) { return s.label == 'Again ' + id && hasActions(s) })
    * match app(hand).subApps.browser.sections.item.live == ['goLive', 'takeDown', 'publishByLocale', 'unpublishByLocale', 'export']
    * match diag().decorators == one.decorators

  Scenario: actions and column added by hand ($type aliases) work alone; with the app in the config too nothing is added twice and the hand-made ones win
    * ctApp(ct, 'Cfg ' + id)
    * assert registered(ct)
    * lightFile(lm + '/decorations/' + lm + '/apps/' + ct + '.yaml', karate.readAsString('config/by-hand-decoration.yaml'))
    * assert served(ct, hasActions)
    # by hand only: the aliases resolve to the module's classes
    * def byHand = app(ct)
    * match ours(byHand) == []
    * match byHand.bean.browser contains { publishClass: 'com.giufaz.magnolia.localepublishing.ui.PublishByLocaleActionDefinition', publishRules: ['JcrIsDeletedRuleDefinition', 'JcrPublishableRuleDefinition', 'SiteLanguagesRuleDefinition'] }
    * match byHand.subApps.browser.sections.item.addActions contains ['publishByLocale', 'unpublishByLocale']
    * match byHand.subApps.browser.sections.item.activationActions == stockActivation
    * def handColumns = mgnl('author', "appColumns('" + ct + "')").browser.tree
    * match handColumns.columns contains 'langs'
    * match handColumns.columns !contains 'publishByLocaleStatus'
    * match handColumns.ours contains { name: 'langs', width: 220.0, label: 'Translations', nodeTypes: ['pbld:item'] }
    # and in the config too
    * enable(ct, 'pbld:item, mgnl:folder')
    * assert applied(ct, ['pbld:item', 'mgnl:folder'])
    * assert served(ct, function(s) { return ours(s).length == 1 })
    * def both = app(ct)
    * match both.subApps.browser contains { publishActions: 1, unpublishActions: 1, publishButtons: 2, unpublishButtons: 2 }
    # the hand-made definition is kept: its label, its node types, its $type
    * match both.subApps.browser.publishByLocale contains { '$type': 'publishByLocaleAction', label: 'By hand' }
    * match karate.keysOf(both.subApps.browser.publishByLocale) !contains 'class'
    * match both.bean.browser.publishNodeTypes == ['pbld:item']
    # the item section keeps its buttons where they were put, the view its column; the folder section had none: it gets them
    * match both.subApps.browser.sections.item.addActions == byHand.subApps.browser.sections.item.addActions
    * match both.subApps.browser.sections.item.activationActions == stockActivation
    * match both.subApps.browser.sections.folder.activationActions == activation
    * match mgnl('author', "appColumns('" + ct + "')").browser.tree == handColumns

  Scenario: an app of the config that does not exist is no error; when it comes it has the actions, without a config change
    * enable(ct, 'pbld:item')
    * assert applied(ct, ['pbld:item'])
    * match app(ct).exists == false
    * def waiting = diag()
    * match waiting.ownDecorators contains 'Java decorator of publish-by-locale for app ' + ct + ' [pbld:item]'
    * match app('items').subApps.browser.sections.item.activationActions == activation
    * ctApp(ct, 'Late ' + id)
    * assert registered(ct)
    * assert served(ct, hasActions)
    * def state = app(ct)
    * match state.subApps.browser.sections.item.activationActions == activation
    * match ours(state) == '#[1]'
    * match diag().ownDecorators == waiting.ownDecorators
    * match diag().decorators == waiting.decorators

  Scenario: lookups of a decorated app do not decorate it again; a change of one app does not decorate the other ones again
    * ctApp(ct, 'Cfg ' + id)
    * handApp(hand, 'Hand ' + id)
    * assert registered(ct)
    * assert registered(hand)
    * config('apps:\n  ' + ct + ':\n    nodeTypes: [pbld:item]\n  ' + hand + ':\n    nodeTypes: [pbld:item]\n')
    * assert applied(ct, ['pbld:item'])
    * assert applied(hand, ['pbld:item'])
    * assert served(ct, hasActions)
    * assert served(hand, hasActions)
    * def unchanged = { decorations: 0, rawInstances: 1, lastModifiedValues: 1 }
    * match mgnl('author', "lookups('" + ct + "', 300)") == unchanged
    * match mgnl('author', "lookups('items', 300)") == unchanged
    * match mgnl('author', "lookups('pages-app', 300)") == unchanged
    # one app changes: one decoration, the other apps keep their definition
    * def handBefore = app(hand)
    * def itemsBefore = app('items')
    * def decorationsBefore = diag().decorations
    * config('apps:\n  ' + ct + ':\n    nodeTypes: [mgnl:folder]\n  ' + hand + ':\n    nodeTypes: [pbld:item]\n')
    * assert applied(ct, ['mgnl:folder'])
    * assert served(ct, function(s) { return s.bean.browser.publishNodeTypes[0] == 'mgnl:folder' })
    * def handAfter = app(hand)
    * match handAfter.lastModified == handBefore.lastModified
    * match handAfter.subApps == handBefore.subApps
    * match app('items').lastModified == itemsBefore.lastModified
    * mgnl('author', "lookups('" + hand + "', 20)")
    * match diag().decorations == decorationsBefore + 1

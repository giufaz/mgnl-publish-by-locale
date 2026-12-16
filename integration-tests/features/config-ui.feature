@ui @configui
Feature: Module config in the AdminCentral: an app turned on and off at runtime, as an editor sees it

  # As config.feature, in the browser: the scenario writes its app and its config decoration in a light module on the
  # author, then opens the app as an editor. Nothing is restarted.

  Background:
    * def ui = call read('ui/admincentral.js')
    * def id = java.util.UUID.randomUUID().toString().substring(0, 8)
    * def lm = 'pblcfg' + id
    * def ct = 'cfgct' + id
    * def item = '/cfgui-' + id
    * def config = function(text) { lightFile(lm + '/decorations/publish-by-locale/config.yaml', text) }
    * def applied = function(types) { return poll(function() { return JSON.stringify(mgnl('author', 'activation()').applied[ct] || null) == JSON.stringify(types); }, 60) }
    * def hasActions = function() { var s = mgnl('author', "appState('" + ct + "')"); return s.exists && s.valid && s.subApps.browser.actions.indexOf('publishByLocale') >= 0 }
    * def fetch = function(lang) { return delivery(publicInstance + '/.rest/delivery/items' + item, { lang: lang, nocache: id + '-' + java.lang.System.nanoTime() }) }
    * configure afterScenario = function() { lightDelete(lm); applied(null) }

  Scenario: an app turned on at runtime has the buttons after Magnolia's and its dialog publishes; turned off, the buttons are gone
    * mgnl('author', "create('pblitems', '" + item + "', sampleItem())")
    * lightFile(lm + '/apps/' + ct + '.yaml', '!content-type:item\nname: ' + ct + '\nlabel: Cfg ' + id + '\n')
    * config('apps:\n  ' + ct + ':\n    nodeTypes: [pbld:item]\n')
    * assert applied(['pbld:item'])
    * assert poll(hasActions, 60)
    * ui.login()
    * ui.openBrowser(ct, item)
    * def actions = ui.actions()
    * def at = actions.indexOf('Publish')
    * match actions.slice(at, at + 5) == ['Publish', 'Publish incl. subnodes', 'Unpublish (disabled)', 'Publish by locale', 'Unpublish by locale (disabled)']
    * match ui.byLocaleActions() == '#[2]'
    * ui.clickAction('Publish by locale')
    * match ui.dialogCheckboxes() == '#[5]'
    * ui.check('French (fr)')
    * ui.clickDialogButton('Publish')
    * ui.waitForDialogClosed()
    * ui.waitForNotification('Published by locale: English (en), French (fr).')
    * match fetch('fr').body.title == 'T fr'
    * match fetch('de').status == 404
    # turned off: an app open in the session keeps the definition it was opened with, as for any change of an app
    * config('apps:\n  ' + ct + ':\n    enabled: false\n    nodeTypes: [pbld:item]\n')
    * assert applied(null)
    * assert poll(function() { return !hasActions() }, 60)
    * ui.closeApp()
    * ui.openBrowser(ct, item)
    * match ui.actions() contains ['Publish', 'Publish incl. subnodes', 'Unpublish']
    * match ui.byLocaleActions() == []
    * ui.screenshot()

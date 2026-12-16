// AdminCentral (Vaadin) steps for the UI features: the features call them, so they read as what an editor does.
// Elements are found by their visible text; the browser is Karate's driver (headless Chromium of the Karate image).
function fn() {
  var d = function () { return karate.driver; };
  var str = function (s) { return JSON.stringify(s); };
  // The first visible element matching css whose text contains text (JavaScript run in the page)
  var visible = function (css, text) {
    return 'Array.from(document.querySelectorAll(' + str(css) + ')).find(function (e) {'
        + ' return e.offsetParent !== null && e.innerText.indexOf(' + str(text) + ') >= 0; })';
  };
  // A real mouse click on that element: Vaadin widgets ignore a scripted element.click(). The element is marked to get
  // a selector of its own
  var clickVisible = function (css, text) {
    d().waitUntil('!!' + visible(css, text));
    d().script('(function () { document.querySelectorAll("[data-pbl-it-click]").forEach(function (e) {'
        + ' e.removeAttribute("data-pbl-it-click"); }); ' + visible(css, text) + '.setAttribute("data-pbl-it-click", "1"); })()');
    d().mouse('[data-pbl-it-click]').click();
  };
  var ui = {};

  ui.login = function () {
    d().setUrl(author + '/.magnolia/admincentral');
    d().waitFor('input[name=mgnlUserPSWD]');
    d().input('input[name=mgnlUserId]', mgnlUser);
    d().input('input[name=mgnlUserPSWD]', mgnlPassword);
    d().script("document.querySelector('input[name=mgnlUserPSWD]').form.submit()");
    d().waitFor('.v-app');
    // The first superuser login on a fresh instance shows the notice about usage statistics, which blocks the apps
    karate.pause(3000);
    if (d().script('!!' + visible('body *', 'Help make Magnolia better'))) {
      clickVisible('.v-button', 'OK');
      d().waitUntil('!' + visible('body *', 'Help make Magnolia better'));
    }
  };

  // For warmup/warmup.feature: logs in and opens an app, again and again until it works or the seconds are over
  ui.warmUp = function (seconds) {
    var deadline = java.lang.System.currentTimeMillis() + seconds * 1000;
    var attempt = 0;
    while (true) {
      attempt++;
      try {
        ui.login();
        d().script('window.location.hash = ' + str('app:items:browser;/:treeview:'));
        d().waitUntil("!!document.querySelector('.v-actionbar')");
        karate.log('AdminCentral is warm (attempt ' + attempt + ')');
        return;
      } catch (e) {
        karate.log('AdminCentral is still warming up (attempt ' + attempt + '): ' + e);
        if (java.lang.System.currentTimeMillis() > deadline) {
          karate.fail('the AdminCentral did not open an app within ' + seconds + ' seconds');
        }
        d().clearCookies(); // a new attempt starts from the login form
      }
    }
  };

  return ui;
}

@ignore
Feature: Test driver: runs one call of lib.groovy on the author or the public instance, returns its result as JSON

  Scenario:
    * def base = on == 'public' ? publicInstance : author
    Given url base + '/.rest/pbl-demo/groovy'
    And header Content-Type = 'text/plain'
    # explicit: features that read the Delivery API anonymously turn the configured headers off
    And header Authorization = 'Basic ' + karate.properties['mgnl.authToken']
    And request lib + '\nout.print(toJson(' + script + '))\nnull'
    When method post
    Then status 200
    * def text = karate.toString(response)
    * if (text.indexOf('EXCEPTION') == 0) karate.fail('Driver call failed: ' + script + '\n' + text)
    * def result = karate.fromString(text)

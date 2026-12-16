@ignore
Feature: Anonymous Delivery request: GET url with params and headers, returns status, body and headers

  Scenario:
    * configure headers = null
    Given url target
    And params (params || {})
    And headers (headers || {})
    When method get
    * def result = ({ status: responseStatus, body: response, language: karate.response.header('Content-Language') })

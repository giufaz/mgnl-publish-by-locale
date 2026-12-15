@smoke
Feature: Magnolia starts with the module

  Scenario Outline: the module and the demo are installed on the <instance> instance
    * def versions = mgnl('<instance>', "moduleVersions(['publish-by-locale', 'publish-by-locale-demo'])")
    * match versions == { 'publish-by-locale': '#(projectVersion)', 'publish-by-locale-demo': '#(projectVersion)' }

    Examples:
      | instance |
      | author   |
      | public   |

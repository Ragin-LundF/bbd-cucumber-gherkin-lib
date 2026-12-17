@body_placeholders
Feature: Context placeholders in request and expected response bodies
  Background:
    Given that all file paths are relative to "features/body_placeholders/"
    When executing an authorized POST call to "/api/v1/generated/id" with previously given body
    Then I ensure that the status code of the response is 201
    And I store the string of the field "$.regexValue" in the context "GENERATED_ID" for later usage


  Scenario: Send and expect a stored id with inline bodies
    Given that the body of the request is
    """
    {
      "name": "${GENERATED_ID}",
      "ids": ["first", "${GENERATED_ID}"]
    }
    """
    When executing an authorized POST call to "/api/v1/body/manipulate" with previously given body
    Then I ensure that the status code of the response is 201
    And I ensure that the body of the response is equal to
    """
    {
      "newName": "${GENERATED_ID}",
      "newIds": ["first", "${GENERATED_ID}"]
    }
    """
    # proves that the request carried the resolved id, so the placeholder comparison above is no literal match
    And I ensure that the body of the response contains the following fields and values
      | $.newName   | ${json-unit.matches:isValidUUID} |
      | $.newIds[1] | ${json-unit.matches:isValidUUID} |


  Scenario: Send and expect a stored id with bodies from files
    When executing an authorized POST call to "/api/v1/body/manipulate" with the body from file "requests/request.json"
    Then I ensure that the response code is 201 and the body is equal to the file "responses/response.json"
    And I ensure that the body of the response is equal to the file "responses/response.json"
    # proves that the request carried the resolved id, so the placeholder comparison above is no literal match
    And I ensure that the body of the response contains the following fields and values
      | $.newName   | ${json-unit.matches:isValidUUID} |
      | $.newIds[1] | ${json-unit.matches:isValidUUID} |


  Scenario: A body edited by a set-property sentence keeps its placeholders
    Given that the file "requests/request.json" is used as the body
    And I set the value of the previously given body property "ids[0]" to "edited"
    When executing an authorized POST call to "/api/v1/body/manipulate" with previously given body
    Then I ensure that the response code is 201 and the body is equal to
    """
    {
      "newName": "${GENERATED_ID}",
      "newIds": ["edited", "${GENERATED_ID}"]
    }
    """
    # proves that the request carried the resolved id, so the placeholder comparison above is no literal match
    And I ensure that the body of the response contains the following fields and values
      | $.newName   | ${json-unit.matches:isValidUUID} |
      | $.newIds[1] | ${json-unit.matches:isValidUUID} |


  Scenario: The stored body is resolved again with the current context value for every call
    Given that the body of the request is
    """
    {
      "name": "${CUSTOMER}",
      "ids": []
    }
    """
    And that the context contains the key "CUSTOMER" with the value "first customer"
    When executing an authorized POST call to "/api/v1/body/manipulate" with previously given body
    Then I ensure that the body of the response is equal to
    """
    { "newName": "first customer", "newIds": [] }
    """
    Given that the context contains the key "CUSTOMER" with the value "second customer"
    When executing an authorized POST call to "/api/v1/body/manipulate" with previously given body
    Then I ensure that the body of the response is equal to
    """
    { "newName": "${CUSTOMER}", "newIds": [] }
    """


  Scenario: Poll with placeholders in the request body and in the expected body
    Given that a request polls every 1 seconds for 1 times
    And that the API path is "/api/v1/body/manipulate"
    And that the body of the request is
    """
    { "name": "${GENERATED_ID}", "ids": [] }
    """
    When executing an authorized POST poll request until the response code is 201 and the body is equal to
    """
    { "newName": "${GENERATED_ID}", "newIds": [] }
    """
    And I ensure that the body of the response contains the following fields and values
      | $.newName | ${json-unit.matches:isValidUUID} |

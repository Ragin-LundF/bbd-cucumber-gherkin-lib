Feature: Select the REST client of a scenario

  The test application declares the clients "partner" and "audit". Its own BddRestClient sends the name of a
  named client in a header, which "/api/v1/client" echoes. The client "default" sends no such header.
  Requests to "/api/v1/partner" go to the service "partner-api", which names the client "partner".
  The scenario "The next scenario starts with the default client again" relies on running right after the one
  before it (file order, no parallel scenarios).

  Scenario: Switch to a named client in the middle of a scenario and back to the default client
    When executing a GET call to "/api/v1/client"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {"client": "none"}
    """
    Given that the REST client "partner" is used
    When executing a GET call to "/api/v1/client"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {"client": "partner"}
    """
    Given that the REST client "default" is used
    When executing a GET call to "/api/v1/client"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {"client": "none"}
    """

  Scenario: A selected client stays until the scenario ends
    Given that the REST client "audit" is used
    When executing a GET call to "/api/v1/client"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {"client": "audit"}
    """
    Given that the context contains the key "STEP_BETWEEN" with the value "any"
    When executing a GET call to "/api/v1/client"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {"client": "audit"}
    """

  Scenario: The next scenario starts with the default client again
    When executing a GET call to "/api/v1/client"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {"client": "none"}
    """

  Scenario: The client name comes from a scenario context key
    Given that the context contains the key "CLIENT" with the value "partner"
    And that the REST client "CLIENT" is used
    When executing a GET call to "/api/v1/client"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {"client": "partner"}
    """

  Scenario: A request to a service that names its client uses that client
    When executing a GET call to "/api/v1/partner/client"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {"client": "partner"}
    """

  Scenario: The client sentence wins over the client of the service
    Given that the REST client "audit" is used
    When executing a GET call to "/api/v1/partner/client"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {"client": "audit"}
    """
    Given that the REST client "default" is used
    When executing a GET call to "/api/v1/partner/client"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {"client": "partner"}
    """

  Scenario: The client of a service applies only to requests to that service
    When executing a GET call to "/api/v1/partner/client"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {"client": "partner"}
    """
    When executing a GET call to "/api/v1/client"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {"client": "none"}
    """

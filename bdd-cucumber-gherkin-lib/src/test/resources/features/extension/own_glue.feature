Feature: Own glue of a consumer project

  Scenario: An own sentence on top of BaseRESTExecutionGlue runs together with the library sentences
    When my own glue executes a GET call to "/api/v1/jsonWithExtraFields"
    Then I ensure that the response code is 200 and the body is equal to
    """
    {
      "exists": "this field exists",
      "isIgnored": "New field is ignored",
      "isIgnoredToo": "New field is ignored too"
    }
    """

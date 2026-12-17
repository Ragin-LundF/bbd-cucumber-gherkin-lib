// Fixture for DeprecationKonsistTests. It lives in test resources, so it is never compiled and stays out of the
// production scope the rule checks. Its package is outside com.ragin.bdd.cucumber so the package-scoped test rules
// of TestKonsistTests (class names ending in Tests, private members) do not apply to it.
package com.ragin.bdd.architecture.deprecation

class DeprecationSamples(
    @Deprecated(message = "Use newProperty. Will be removed in 5.0.0.")
    val compliantConstructorProperty: String,
    @Deprecated(message = "Use newProperty.")
    val constructorPropertyWithoutTarget: String,
) {
    @Deprecated("Use newFunction. Will be removed in 5.0.0.")
    fun compliantPositional() {}

    @Deprecated(
        message = "Use newFunction. Will be removed in 6.0.0.",
        replaceWith = ReplaceWith("newFunction()"),
    )
    val compliantNamed = 1

    @Deprecated("Will be removed in the next major release.")
    fun withoutVersion() {}

    @Deprecated("Use newFunction. Will be removed in 4.3.0.")
    fun compliantMinorTarget() {}

    @Deprecated("Will be removed in 4.3.1.")
    fun patchTarget() {}

    @Deprecated("Will be removed in 4.0.0.")
    fun releasedTarget() {}

    @Deprecated(message = "Use newFunction.", replaceWith = ReplaceWith("newFunction() // Will be removed in 5.0.0"))
    fun targetOnlyInReplaceWith() {}

    @kotlin.Deprecated("Use newFunction.")
    fun qualifiedWithoutTarget() {}

    @java.lang.Deprecated
    fun javaDeprecated() {}

    @java.lang.Deprecated(since = "Will be removed in 5.0.0")
    fun javaDeprecatedWithText() {}

    class Nested {
        @Deprecated("Use newFunction.")
        fun nestedWithoutTarget() {}
    }
}

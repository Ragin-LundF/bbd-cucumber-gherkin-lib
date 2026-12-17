// Fixture for DeprecationKonsistTests. It lives in test resources, so it is never compiled and stays out of the
// production scope the rule checks.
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

    @Deprecated("Will be removed in 4.3.0.")
    fun minorTarget() {}

    @kotlin.Deprecated("Use newFunction.")
    fun qualifiedWithoutTarget() {}

    @java.lang.Deprecated
    fun javaDeprecated() {}

    class Nested {
        @Deprecated("Use newFunction.")
        fun nestedWithoutTarget() {}
    }
}

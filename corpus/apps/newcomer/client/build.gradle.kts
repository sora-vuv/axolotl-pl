plugins {
    application
    id("org.axl.lang")
}

dependencies {
    implementation("com.fasterxml.jackson.core:jackson-databind:2.20.0")
}

application {
    mainClass = "client.Main"
}

axl {
    trustedPackages = listOf("com.sun.net.httpserver")
}

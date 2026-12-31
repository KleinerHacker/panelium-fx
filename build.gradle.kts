/*
 * Copyright (c) KleinerHacker alias Pfeiffer C Soft 2026-2027.
 * This work is licensed under the Apache License, Version 2.0.
 * You may not use this file except in compliance with the License.
 * You may obtain a copy of the License at:
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, this software is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and limitations.
 */

import com.github.jk1.license.render.ReportRenderer

plugins {
    kotlin("jvm") version "2.5.0"
    `java-library`
    `maven-publish`
    id("org.openjfx.javafxplugin") version "0.1.0"
    id("org.jetbrains.kotlinx.kover") version "0.9.11"
    id("org.jetbrains.dokka") version "2.3.1"
    id("org.cyclonedx.bom") version "3.6.1"
    id("com.github.jk1.dependency-license-report") version "3.1.6"
    id("app.cash.licensee") version "1.14.1"
}

group = "org.pcsoft.framework"

// A release passes the tag as -PreleaseVersion=<tag>; a local build stays on the snapshot.
version = (project.findProperty("releaseVersion") as String?)?.takeIf { it.isNotBlank() } ?: "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

java {
    withSourcesJar()
}

// Publishes the library (main jar + sources jar) to GitHub Packages so it can be consumed via
// Maven/Gradle. Credentials come from the environment - GITHUB_TOKEN is provided by GitHub
// Actions automatically; locally they fall back to empty strings, which simply makes `publish`
// fail authentication rather than fail to configure.
publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])

            pom {
                licenses {
                    license {
                        name.set("The Apache License, Version 2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                        distribution.set("repo")
                    }
                }
            }
        }
    }

    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/KleinerHacker/panelium-fx")
            credentials {
                username = System.getenv("GITHUB_ACTOR") ?: ""
                password = System.getenv("GITHUB_TOKEN") ?: ""
            }
        }
    }
}

kotlin {
    jvmToolchain(25)
}

// All production code is Kotlin, so javac only compiles module-info.java. It has to see the Kotlin
// output as part of the module, otherwise every exported package is reported as empty.
tasks.named<JavaCompile>("compileJava") {
    val kotlinClasses = layout.buildDirectory.dir("classes/kotlin/main")
    dependsOn(tasks.named("compileKotlin"))
    options.compilerArgumentProviders.add(CommandLineArgumentProvider {
        listOf("--patch-module", "org.pcsoft.framework.panelium.fx=${kotlinClasses.get().asFile}")
    })
}

javafx {
    version = "25"
    // javafx.fxml is needed for FXMLLoader / <fx:root> (the caption bar view and the ChromePane view).
    modules("javafx.controls", "javafx.fxml")
    // Expose JavaFX transitively: the public API of this library uses JavaFX types.
    configuration = "api"
}

sourceSets {
    create("demo") {
        kotlin.srcDir("src/demo/kotlin")
        resources.srcDir("src/demo/resources")
    }
}

configurations.named("demoImplementation") {
    extendsFrom(configurations["implementation"], configurations["api"])
}

// The demo source set names src/demo/resources explicitly on top of the convention dir of the
// same name, so every demo resource is seen twice; keep the last copy instead of failing.
tasks.named<Copy>("processDemoResources") {
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
}

dependencies {
    // MVVM wiring for the chrome components; kept internal, never exposed in the public API.
    implementation("de.saxsys:mvvmfx:1.8.0")

    testImplementation(kotlin("test"))
    // Headless JavaFX UI tests: TestFX drives the scene graph, Monocle provides the offscreen
    // toolkit so the suite runs without a display (locally and in CI).
    testImplementation("org.testfx:testfx-core:4.0.18")
    testImplementation("org.testfx:testfx-junit5:4.0.18")
    testImplementation("org.testfx:openjfx-monocle:21.0.2")

    "demoImplementation"(sourceSets["main"].output)
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

tasks.test {
    useJUnitPlatform()

    // Run the JavaFX suite headless: Monocle's offscreen toolkit plus the software pipeline, so
    // no display server is needed on a developer machine or on a CI runner.
    systemProperty("testfx.robot", "glass")
    systemProperty("testfx.headless", "true")
    systemProperty("glass.platform", "Monocle")
    systemProperty("monocle.platform", "Headless")
    systemProperty("prism.order", "sw")
    systemProperty("java.awt.headless", "true")
}

tasks.register<JavaExec>("runDemo") {
    group = "demo"
    description = "Run the ChromePane demo application (visual, manual check)"
    mainClass.set("org.pcsoft.framework.panelium.demo.ChromeDemoAppKt")
    classpath = sourceSets["demo"].runtimeClasspath
}

tasks.register<JavaExec>("runLogoShowcase") {
    group = "demo"
    description = "Run the logo.png look-alike window (visual, manual check)"
    mainClass.set("org.pcsoft.framework.panelium.demo.LogoShowcaseAppKt")
    classpath = sourceSets["demo"].runtimeClasspath
}

tasks.register<JavaExec>("runChromeExampleShowcase") {
    group = "demo"
    description = "Run the Panelium Chrome complex-example window from the MkDocs pages (visual, manual check)"
    mainClass.set("org.pcsoft.framework.panelium.demo.ChromeExampleShowcaseAppKt")
    classpath = sourceSets["demo"].runtimeClasspath
}

tasks.register<JavaExec>("runMenuPaneShowcase") {
    group = "demo"
    description = "Run the standalone FXMenuPane showcase window (visual, manual check)"
    mainClass.set("org.pcsoft.framework.panelium.demo.MenuPaneShowcaseAppKt")
    classpath = sourceSets["demo"].runtimeClasspath
}

// The licence report is written into the root build dir, so the MkDocs tasks find one place.
licenseReport {
    outputDir = layout.buildDirectory.dir("licences").get().asFile.absolutePath
    renderers = arrayOf<ReportRenderer>(
        com.github.jk1.license.render.JsonReportRenderer(),
        com.github.jk1.license.render.SimpleHtmlReportRenderer()
    )
}

licensee {
    listOf(
        "Apache-2.0",
        "MIT",
    ).forEach(::allow)

    // JavaFX publishes GPL-2.0 with Classpath Exception, but only as a URL - it carries no SPDX id
    // in its POM, so it has to be allowed by that URL.
    allowUrl("https://openjdk.java.net/legal/gplv2+ce.html") {
        because("GPL-2.0 with Classpath Exception")
    }

    // typetools names Apache-2.0 only as a plain http URL in its POM, without an SPDX id.
    allowUrl("http://apache.org/licenses/LICENSE-2.0") {
        because("Apache-2.0")
    }

    // eu.lestard:doc-annotations (transitive via mvvmfx) carries the MIT licence URL wrapped in
    // single quotes in its POM, so it matches neither the SPDX id nor the plain URL.
    allowUrl("'http://opensource.org/licenses/mit-license'") {
        because("MIT")
    }
}

tasks {
    //region Dokka
    register<Copy>("copyDokka") {
        group = "dokka"
        description = "Copy all Dokka to MkDocs"
        from(layout.buildDirectory.dir("dokka"))
        into(File("docs/docs/dokka"))
        dependsOn("dokkaGeneratePublicationHtml")
    }

    register<Delete>("deleteDokka") {
        group = "dokka"
        description = "Delete Dokka"
        delete(File("docs/docs/dokka"))
    }
    //endregion

    //region Licencing
    register<Copy>("copyLicenceReport") {
        group = "licencing"
        description = "Copy licence report to MkDocs"
        from(layout.buildDirectory.dir("licences"))
        into(File("docs/docs/licences"))
        dependsOn("generateLicenseReport")
    }

    register<Delete>("deleteLicenceReport") {
        group = "licencing"
        description = "Delete licence report"
        delete(File("docs/docs/licences"))
    }
    //endregion

    //region MkDocs
    // mike spawns `mkdocs` as a subprocess; on Windows the Python Scripts dir
    // (where mkdocs.exe lives) is often not on PATH. Resolve it once and prepend
    // it to PATH for the mike tasks. In CI (setup-python) it is already on PATH.
    val pythonScriptsDir: String? by lazy {
        runCatching {
            providers.exec {
                commandLine("python", "-c", "import sysconfig; print(sysconfig.get_path('scripts'))")
            }.standardOutput.asText.get().trim().ifEmpty { null }
        }.getOrNull()
    }

    fun Exec.withMikePath() {
        pythonScriptsDir?.let { dir ->
            environment("PATH", dir + File.pathSeparator + System.getenv("PATH"))
        }
    }

    register<Exec>("installMkDocs") {
        group = null
        description = "Install mkdocs"
        workingDir = file("docs")
        commandLine("python", "-m", "pip", "install", "--upgrade", "mkdocs")
    }

    register<Exec>("installMkDocsMaterial") {
        group = null
        description = "Install mkdocs-material"
        workingDir = file("docs")
        commandLine("python", "-m", "pip", "install", "--upgrade", "mkdocs-material")
    }

    register<Exec>("installMkDocsI18n") {
        group = null
        description = "Install mkdocs-static-i18n"
        workingDir = file("docs")
        commandLine("python", "-m", "pip", "install", "--upgrade", "mkdocs-static-i18n")
    }

    register<Exec>("installGitHubPages") {
        group = null
        description = "Install ghp-import"
        workingDir = file("docs")
        commandLine("python", "-m", "pip", "install", "--upgrade", "ghp-import")
    }

    register<Exec>("installMike") {
        group = null
        description = "Install mike for versioned docs deployment"
        workingDir = file("docs")
        commandLine("python", "-m", "pip", "install", "--upgrade", "mike")
    }

    register("installDocs") {
        group = "MKDocs"
        description = "Install mkdocs and dependencies"
        dependsOn("installMkDocs")
        dependsOn("installMkDocsMaterial")
        dependsOn("installMkDocsI18n")
        dependsOn("installGitHubPages")
        dependsOn("installMike")
    }

    register<Exec>("runDocs") {
        group = "MKDocs"
        description = "Run mkdocs serve and open browser (no version selector - that only appears on the deployed site)"
        workingDir = file("docs")
        commandLine("python", "-m", "mkdocs", "serve", "-o", "-w", ".", "-w", "./docs")
        dependsOn("installDocs", "copyDokka", "copyLicenceReport")
        finalizedBy("deleteDokka", "deleteLicenceReport")
    }

    register<Exec>("buildDocs") {
        group = "MKDocs"
        description =
            "Build the mkdocs site into build/docs (per mkdocs.yml site_dir; no serve, no deploy) - usable as a generation test"
        workingDir = file("docs")
        // --strict fails the build on warnings (broken links, missing pages ...) so it acts as a test;
        // --clean wipes the previous output first.
        commandLine("python", "-m", "mkdocs", "build", "--clean", "--strict")
        dependsOn("installDocs", "copyDokka", "copyLicenceReport")
        finalizedBy("deleteDokka", "deleteLicenceReport")
    }

    register<Exec>("deployDocs") {
        group = "MKDocs"
        description =
            "Deploy a versioned docs snapshot via mike. Pass -PdocsVersion=<tag>; falls back to \"snapshot\" if no tag is given. Requires a pre-configured git push target."
        workingDir = file("docs")
        val ver = (project.findProperty("docsVersion") as String?)?.takeIf { it.isNotBlank() }
            ?: "snapshot"
        val setLatest = ver != "snapshot" && (project.findProperty("setLatest") as String?) != "false"
        val args = buildList {
            add("python"); add("-c"); add("from mike.driver import main; main()"); add("deploy"); add("--push")
            if (setLatest) {
                add("--update-aliases"); add(ver); add("latest")
            } else add(ver)
        }
        commandLine(args)
        withMikePath()
        dependsOn("installDocs", "copyDokka", "copyLicenceReport")
        finalizedBy("deleteDokka", "deleteLicenceReport")
    }

    register<Exec>("setDefaultDocs") {
        group = "MKDocs"
        description =
            "Set the default docs version shown at the root URL via mike (run once after the first release deploy)."
        workingDir = file("docs")
        commandLine("python", "-c", "from mike.driver import main; main()", "set-default", "--push", "latest")
        withMikePath()
        dependsOn("installDocs")
    }
    //endregion
}

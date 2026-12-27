/*
 * MobibotBuild.java
 *
 * Copyright (c) 2004-2026 Erik C. Thauvin (erik@thauvin.net)
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 *   Redistributions of source code must retain the above copyright notice, this
 *   list of conditions and the following disclaimer.
 *
 *   Redistributions in binary form must reproduce the above copyright notice,
 *   this list of conditions and the following disclaimer in the documentation
 *   and/or other materials provided with the distribution.
 *
 *   Neither the name of this project nor the names of its contributors may be
 *   used to endorse or promote products derived from this software without
 *   specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package net.thauvin.erik;

import rife.bld.BuildCommand;
import rife.bld.Project;
import rife.bld.dependencies.Repository;
import rife.bld.extension.*;
import rife.bld.extension.tools.IOTools;
import rife.bld.operations.exceptions.ExitStatusException;
import rife.bld.publish.PomBuilder;
import rife.tools.FileUtils;
import rife.tools.exceptions.FileUtilsErrorException;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.Attributes;
import java.util.logging.ConsoleHandler;
import java.util.logging.Level;
import java.util.logging.Logger;

import static rife.bld.dependencies.Repository.*;
import static rife.bld.dependencies.Scope.*;

public class MobibotBuild extends Project {

    private static final String DETEKT_BASELINE = "config/detekt/baseline.xml";
    final File apiBuildDirectory = new File(buildDirectory(), "api");
    final File apiSourceDirectory = new File("api/src/main/kotlin");
    final File generatedDirectory = new File(srcDirectory(), "generated");
    final File srcMainKotlin = new File(srcMainDirectory(), "kotlin");
    final File testResultsDirectory = IOTools.resolveFile(buildDirectory(), "test-results", "test");

    public MobibotBuild() {
        pkg = "net.thauvin.erik.mobibot";
        name = "mobibot";
        version = version(1, 0, 0, "rc+" +
                DateTimeFormatter.ofPattern("yyyyMMddHHmmss").format(LocalDateTime.now()));

        mainClass = pkg + ".Mobibot";

        javaRelease = 21;

        autoDownloadPurge = true;
        downloadSources = true;

        repositories = List.of(
                MAVEN_LOCAL,
                MAVEN_CENTRAL,
                new Repository("https://jitpack.io"),
                CENTRAL_SNAPSHOTS,
                RIFE2_SNAPSHOTS);

        var bytebuddy = version(1, 18, 17);
        var junit = version(6, 1, 3);
        var kotlin = bom("org.jetbrains.kotlin", "kotlin-bom", version(2, 5, 0));
        var okhttp = version(5, 5, 1);
        scope(compile)
                // PircBotX
                .include(dependency("com.github.pircbotx", "pircbotx", "2.3.1"))
                // Commons (mostly for PircBotX)
                .include(dependency("org.apache.commons", "commons-lang3", "3.22.0"))
                .include(dependency("org.apache.commons", "commons-text", "1.15.0"))
                .include(dependency("commons-codec", "commons-codec", "1.23.0"))
                .include(dependency("commons-net", "commons-net", "3.13.0"))
                // Google
                .include(dependency("com.google.code.gson", "gson", "2.15.0"))
                .include(dependency("com.google.guava", "guava", "33.7.1-jre"))
                // Kotlin
                .include(kotlin)
                .include(dependency("org.jetbrains.kotlin", "kotlin-stdlib"))
                .include(dependency("org.jetbrains.kotlinx", "kotlinx-coroutines-core", "1.11.0"))
                .include(dependency("org.jetbrains.kotlinx", "kotlinx-cli-jvm", "0.3.6"))
                // Logging
                .include(dependency("org.slf4j", "slf4j-api", "2.0.20"))
                .include(bom("org.apache.logging.log4j", "log4j-bom", "2.26.1"))
                .include(dependency("org.apache.logging.log4j", "log4j-api"))
                .include(dependency("org.apache.logging.log4j", "log4j-core"))
                .include(dependency("org.apache.logging.log4j", "log4j-slf4j2-impl"))
                // LangChain4J
                .include(dependency("com.fasterxml.jackson.core", "jackson-databind", "2.23.1"))
                .include(bom("dev.langchain4j", "langchain4j-bom", "1.25.0"))
                .include(dependency("dev.langchain4j", "langchain4j"))
                .include(dependency("dev.langchain4j", "langchain4j-core"))
                .include(dependency("dev.langchain4j", "langchain4j-open-ai"))
                .include(dependency("dev.langchain4j", "langchain4j-google-ai-gemini"))
                // Misc.
                .include(dependency("com.github.ben-manes.caffeine", "caffeine", "3.3.1"))
                .include(dependency("com.rometools", "rome", "2.2.0"))
                .include(dependency("com.squareup.okhttp3", "okhttp-jvm", okhttp))
                .include(dependency("net.aksingh", "owm-japis", "2.5.3.0")
                        .exclude("com.squareup.okhttp3", "okhttp"))
                .include(dependency("net.objecthunter", "exp4j", "0.4.8"))
                .include(dependency("org.json", "json", "20261213"))
                .include(dependency("org.jsoup", "jsoup", "1.24.1"))
                // Thauvin
                .include(dependency("net.thauvin.erik", "cryptoprice", "1.1.0"))
                .include(dependency("net.thauvin.erik", "frankfurter4j", "1.0.0"))
                .include(dependency("net.thauvin.erik", "pinboard-poster", "1.3.0-SNAPSHOT"))
                .include(dependency("net.thauvin.erik.urlencoder", "urlencoder-lib-jvm", "1.6.0"));
        scope(provided)
                .include(dependency("com.github.spotbugs", "spotbugs-annotations",
                        version(4, 10, 5)));
        scope(test)
                // bld
                .include(dependency("com.uwyn.rife2", "bld-extensions-testing-helpers",
                        version(1, 1, 0, "SNAPSHOT")))
                // Mockito
                .include(dependency("net.bytebuddy", "byte-buddy", bytebuddy))
                .include(dependency("net.bytebuddy", "byte-buddy-agent", bytebuddy))
                .include(dependency("org.mockito.kotlin", "mockito-kotlin",
                        version(6, 4, 0)))
                // MockWebserver
                .include(dependency("com.squareup.okhttp3", "mockwebserver", okhttp))
                // AssertK
                .include(dependency("com.willowtreeapps.assertk", "assertk-jvm",
                        version(0, 28, 1)))
                // JUnit
                .include(dependency("org.jetbrains.kotlin", "kotlin-test-junit5"))
                .include(dependency("org.junit.jupiter", "junit-jupiter", junit))
                .include(dependency("org.junit.platform", "junit-platform-console-standalone", junit))
                .include(dependency("org.junit.platform", "junit-platform-launcher", junit));

        List<String> jars = new ArrayList<>();
        runtimeClasspathJars().forEach(f -> jars.add("./lib/" + f.getName()));
        compileClasspathJars().forEach(f -> jars.add("./lib/" + f.getName()));
        jarOperation()
                .manifestAttribute(Attributes.Name.MAIN_CLASS, mainClass())
                .manifestAttribute(Attributes.Name.CLASS_PATH, ". " + String.join(" ", jars));

        jarSourcesOperation().sourceDirectories(srcMainKotlin, apiSourceDirectory);
    }

    @Override
    public void clean() throws Exception {
        var deploy = new File("deploy");
        if (deploy.exists()) {
            FileUtils.deleteDirectory(deploy);
        }
        super.clean();
    }

    @BuildCommand(summary = "Compiles the Kotlin project")
    @Override
    public void compile() throws Exception {
        releaseInfo();

        var apiOp = new CompileKotlinOperation()
                .fromProject(this)
                .buildMainDirectory(apiBuildDirectory)
                .mainSourceDirectories(apiSourceDirectory);
        apiOp.mainSourceDirectories().clear();
        apiOp.mainSourceDirectories(apiSourceDirectory);
        apiOp.testSourceDirectories().clear();
        apiOp.compileMainClasspath().clear();
        compileClasspathJars().forEach(f -> apiOp.compileMainClasspath(f.getAbsolutePath()));
        providedClasspathJars().forEach(f -> apiOp.compileMainClasspath(f.getAbsolutePath()));
        apiOp.compileOptions().languageVersion("2.5").progressive(true).verbose(false);
        apiOp.execute();

        var op = new CompileKotlinOperation()
                .fromProject(this)
                .mainSourceDirectories(generatedDirectory, apiSourceDirectory);
        providedClasspathJars().forEach(f -> op.compileMainClasspath().add(f.getAbsolutePath()));
        op.compileOptions().languageVersion("2.5").progressive(true).verbose(false);
        op.execute();
    }

    @Override
    public void updates() throws Exception {
        super.updates();
        pomRoot();
    }

    @Override
    public void test() throws Exception {
        var op = testOperation().fromProject(this);
        op.testToolOptions().reportsDir(testResultsDirectory);
        op.execute();
    }

    public static void main(String[] args) {
        var level = Level.INFO;
        var logger = Logger.getLogger("rife.bld.extension");
        var consoleHandler = new ConsoleHandler();

        consoleHandler.setLevel(level);
        logger.addHandler(consoleHandler);
        logger.setLevel(level);
        logger.setUseParentHandlers(false);

        new MobibotBuild().start(args);
    }

    @BuildCommand(summary = "Copies all needed files to the deploy directory")
    public void deploy() throws FileUtilsErrorException {
        var deploy = new File("deploy");
        var lib = new File(deploy, "lib");
        var ignore = lib.mkdirs();
        FileUtils.copyDirectory(new File("properties"), deploy);
        for (var jar : compileClasspathJars()) {
            FileUtils.copy(jar, new File(lib, jar.getName()));
        }
        for (var jar : runtimeClasspathJars()) {
            FileUtils.copy(jar, new File(lib, jar.getName()));
        }
        FileUtils.copy(new File(buildDistDirectory(), jarFileName()), new File(deploy, "mobibot.jar"));
    }

    @BuildCommand(summary = "Checks source with Detekt")
    public void detekt() throws ExitStatusException, IOException, InterruptedException {
        new DetektOperation()
                .fromProject(this)
                .baseline(DETEKT_BASELINE)
                .execute();
    }

    @BuildCommand(value = "detekt-baseline", summary = "Creates the Detekt baseline")
    public void detektBaseline() throws ExitStatusException, IOException, InterruptedException {
        new DetektOperation()
                .fromProject(this)
                .baseline(DETEKT_BASELINE)
                .createBaseline(true)
                .execute();
    }

    @BuildCommand(summary = "Generates JaCoCo Reports")
    public void jacoco() throws Exception {
        var op = new JacocoReportOperation().fromProject(this);
        op.testToolOptions("--reports-dir=" + testResultsDirectory.getAbsolutePath());
        op.execute();
    }

    @BuildCommand(value = "pom-root", summary = "Generates the POM file in the root directory")
    public void pomRoot() throws FileUtilsErrorException {
        PomBuilder.generateInto(publishOperation().fromProject(this).info(), dependencies(),
                new File("pom.xml"));
    }

    @BuildCommand(value = "release-info", summary = "Generates the ReleaseInfo class")
    public void releaseInfo() throws Exception {
        new GeneratedVersionOperation()
                .fromProject(this)
                .classTemplate(new File(workDirectory(), "release-info.txt"))
                .className("ReleaseInfo")
                .packageName(pkg)
                .directory(generatedDirectory)
                .extension(".kt")
                .execute();
    }

    @BuildCommand(summary = "Runs the JUnit reporter")
    public void reporter() throws Exception {
        new JUnitReporterOperation()
                .fromProject(this)
                .failOnSummary(true)
                .execute();
    }

    @BuildCommand(summary = "Runs SpotBugs on this project")
    public void spotbugs() throws Exception {
        new SpotBugsOperation()
                .fromProject(this)
                .home("/opt/spotbugs")
                .sourcePath(srcMainKotlin)
                .exclude("config/excludeFilter.xml")
                .execute();
    }
}

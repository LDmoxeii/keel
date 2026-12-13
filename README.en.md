# Keel

[![CI](https://github.com/LDmoxeii/keel/actions/workflows/ci.yml/badge.svg)](https://github.com/LDmoxeii/keel/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.ldmoxeii/keel-runtime-core)](https://central.sonatype.com/artifact/io.github.ldmoxeii/keel-runtime-core)
[![GitHub Release](https://img.shields.io/github/v/release/LDmoxeii/keel)](https://github.com/LDmoxeii/keel/releases)
[![GitHub license](https://img.shields.io/badge/license-MIT-blue.svg)](https://github.com/LDmoxeii/keel/blob/master/LICENSE)
[![Ask DeepWiki](https://deepwiki.com/badge.svg)](https://deepwiki.com/LDmoxeii/keel)

[中文文档](README.md)

Keel is an engineering framework for people and AI to evolve software together. Its current Kotlin/JVM and Spring Web implementation combines DDD, continuous regeneration and structural verification to keep changes reviewable without overwriting hand-written behavior.

## Try a change, not just a scaffold

From the Keel repository root, run the [Web/JPA example](generator/examples/first-web-jpa/check.ps1) with PowerShell 7, JDK 17, Git and access to the Gradle Wrapper dependencies:

```powershell
./generator/examples/first-web-jpa/check.ps1
```

It builds local artifacts and creates a separate application under `build/`. It changes the maximum item code length from 64 to 65, checks for model drift, then regenerates the sources. The CLI verifies the managed declarations. A [Spring test](generator/examples/first-web-jpa/FirstSliceTest.kt) submits an HTTP request and checks that the hand-written callback still stores `created:probe`.

## Start a project

Create a project with [`keel new`](docs/public/commands/new.md). Describe managed structure in [model files](docs/public/reference/model-input.md); keep business decisions in native code. Review [ownership](docs/public/reference/outputs.md) before updating, and run application tests after structural verification.

[Command guide](docs/public/commands/index.md) · [Reference by task](docs/public/index.md) · [MIT license](LICENSE)

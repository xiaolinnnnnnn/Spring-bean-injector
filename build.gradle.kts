plugins {
    id("java")
    id("org.jetbrains.intellij.platform") version "2.2.1"
}

group = "com.xiaolin"
version = "1.0.0"

repositories {
    //    mavenCentral()
    maven {
        url = uri("https://maven.aliyun.com/repository/public")
    }

    intellijPlatform {
        defaultRepositories()
    }
}

// Configure Gradle IntelliJ Platform Plugin
// Read more: https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin.html
intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "223"
            untilBuild = "252.*"
        }
    }
}

dependencies {
    intellijPlatform {
        local("D:\\idea\\IntelliJ IDEA 2024.3.1.1")

        // 添加 Java 插件支持，提供 PSI API
        bundledPlugin("com.intellij.java")
    }

    // JUnit 5 单元测试
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
}

tasks {
    // Set the JVM compatibility versions
    withType<JavaCompile> {
        sourceCompatibility = "17"
        targetCompatibility = "17"
        options.encoding = "UTF-8"
    }

    withType<Test> {
        useJUnitPlatform()
    }

    // ==== 破解测试用配置（正式发布时请删除或注释掉下面整块）====
    // 1. 将主 IDE 的授权文件复制到沙箱 config 目录，解决首次启动的激活弹窗
    // 2. 注入正确的破解 agent (active-agt.jar)，绕过运行时的许可证校验
    //    破解 agent 路径来源于 %APPDATA%/JetBrains/IntelliJIdea2024.3/idea64.exe.vmoptions
    val copyLicenseToSandbox = register<Copy>("copyLicenseToSandbox") {
        from("${System.getenv("APPDATA")}/JetBrains/IntelliJIdea2024.3") {
            include("idea.key")
            include("plugin_PCWMP.license")
        }
        into("build/idea-sandbox/IU-2024.3.1.1/config")
    }
    copyLicenseToSandbox.configure { dependsOn(prepareSandbox) }
    runIde {
        dependsOn(copyLicenseToSandbox)
        jvmArgs = listOf(
            "--add-opens=java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED",
            "--add-opens=java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED",
            "-javaagent:${System.getenv("APPDATA")}\\IntelliJIdea\\active-agt.jar"
        )
    }
    // ==== 破解测试用配置结束 ====

    signPlugin {
        certificateChain.set(System.getenv("CERTIFICATE_CHAIN"))
        privateKey.set(System.getenv("PRIVATE_KEY"))
        password.set(System.getenv("PRIVATE_KEY_PASSWORD"))
    }

    publishPlugin {
        token.set(System.getenv("PUBLISH_TOKEN"))
    }
}

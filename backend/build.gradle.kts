plugins {
	java
	id("org.springframework.boot") version "4.0.3"
	id("io.spring.dependency-management") version "1.1.7"
	jacoco
}

group = "com.talkcs"
version = "0.0.1-SNAPSHOT"
description = "TalkCS University Forum API"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

configurations {
	compileOnly {
		extendsFrom(configurations.annotationProcessor.get())
	}
}

val mockitoAgent = configurations.create("mockitoAgent")

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.springframework.boot:spring-boot-starter-websocket")
	implementation("com.resend:resend-java:3.1.0")
	implementation("io.jsonwebtoken:jjwt-api:0.12.6")
	compileOnly("org.projectlombok:lombok")
	developmentOnly("org.springframework.boot:spring-boot-devtools")
	runtimeOnly("org.postgresql:postgresql")
	runtimeOnly("io.jsonwebtoken:jjwt-impl:0.12.6")
	runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.12.6")
	annotationProcessor("org.projectlombok:lombok")
	testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
	testImplementation("org.springframework.security:spring-security-test")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.springframework.boot:spring-boot-starter-websocket-test")
	testImplementation("com.h2database:h2")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
	mockitoAgent("org.mockito:mockito-core") { isTransitive = false }

}

tasks.withType<Test> {
	useJUnitPlatform()
	jvmArgs("-javaagent:${mockitoAgent.asPath}")
	finalizedBy(tasks.jacocoTestReport) // report is always generated after tests run
}

tasks.jacocoTestReport {
	dependsOn(tasks.test) // tests are required to run before generating the report
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
	jvmArgs("-Xms256m", "-Xmx512m")
}

// ---------------------------------------------------------------------------
// Single executable JAR: bootJar builds the frontend (npm ci, npm run build) and
// packages frontend/dist as static resources, so the backend serves the whole
// application. `test` and `bootRun` do not depend on it and never need Node.js.
// ---------------------------------------------------------------------------
val frontendDir = layout.projectDirectory.dir("../frontend")
val npm = if (System.getProperty("os.name").lowercase().contains("windows")) "npm.cmd" else "npm"

val npmCi by tasks.registering(Exec::class) {
	group = "frontend"
	description = "Installs the frontend dependencies with npm ci."
	workingDir = frontendDir.asFile
	commandLine(npm, "ci")
	inputs.files(frontendDir.file("package.json"), frontendDir.file("package-lock.json"))
	outputs.file(frontendDir.file("node_modules/.package-lock.json"))
}

val buildFrontend by tasks.registering(Exec::class) {
	group = "frontend"
	description = "Builds the frontend into frontend/dist with npm run build."
	dependsOn(npmCi)
	workingDir = frontendDir.asFile
	commandLine(npm, "run", "build")
	inputs.dir(frontendDir.dir("src"))
	inputs.dir(frontendDir.dir("public"))
	inputs.files(
		frontendDir.file("index.html"), frontendDir.file("vite.config.ts"),
		frontendDir.file("package-lock.json"), frontendDir.file("tsconfig.json"),
		frontendDir.file("tsconfig.app.json"), frontendDir.file("tsconfig.node.json"),
	)
	outputs.dir(frontendDir.dir("dist"))
}

tasks.bootJar {
	dependsOn(buildFrontend)
	from(frontendDir.dir("dist")) {
		into("BOOT-INF/classes/static")
	}
}

// Only the executable JAR is produced, so `java -jar build/libs/*.jar` matches one file.
tasks.jar {
	enabled = false
}

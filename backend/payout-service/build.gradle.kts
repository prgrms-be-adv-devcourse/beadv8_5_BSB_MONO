// 정산 서비스: 판매자 × 대회 × 월 단위 정산 내역(Payout)과 지급보류를 관리한다
plugins {
	java
	id("org.springframework.boot")
	id("io.spring.dependency-management")
	id("org.asciidoctor.jvm.convert") // REST Docs: 테스트가 만든 스니펫을 HTML 문서로 묶는다
	id("info.solidsoft.pitest") // 뮤테이션 테스트: ./gradlew :payout-service:pitest (CI에는 걸지 않는다)
}

// 테스트가 코드의 작은 변경(뮤턴트)을 실제로 잡는지 본다. 처음 범위는 돈 계산·날짜 규칙이 있는 domain 패키지
// Payout(584줄)은 크기가 커서 빼고, DB 제약을 보는 Spring 테스트는 느려서 빼고 순수 단위 테스트만 돌린다
pitest {
	pitestVersion = "1.30.2"
	junit5PluginVersion = "1.2.3"
	// 켜 두면 플러그인이 옛 JUnit 런처(1.14)를 test 경로에 넣어 JUnit 6과 부딪힌다. 런처는 Boot BOM 것을 쓴다
	addJUnitPlatformLauncher = false
	targetClasses = setOf("com.bukang.payout.domain.*")
	excludedClasses = setOf("com.bukang.payout.domain.Payout", "com.bukang.payout.domain.Payout$*",
		"com.bukang.payout.domain.exception.*", "com.bukang.payout.domain.Q*") // Q*: QueryDSL이 만든 클래스
	targetTests = setOf("com.bukang.payout.domain.*")
	excludedTestClasses = setOf("com.bukang.payout.domain.PayoutBundleKeyCharacterizationTest",
		"com.bukang.payout.domain.PayoutItemConstraintTest", "com.bukang.payout.domain.PayoutRecoveryConstraintTest",
		"com.bukang.payout.domain.PayoutStatusColumnTest")
	threads = 4
	outputFormats = setOf("HTML", "XML")
	timestampedReports = false
}

// Asciidoctor가 REST Docs 스니펫 매크로(operation::[])를 읽도록 쓰는 확장 전용 설정
val asciidoctorExt: Configuration by configurations.creating

val integrationTest = sourceSets.create("integrationTest") {
	compileClasspath += sourceSets.main.get().output
	runtimeClasspath += sourceSets.main.get().output
}
configurations[integrationTest.implementationConfigurationName].extendsFrom(configurations.testImplementation.get())
configurations[integrationTest.runtimeOnlyConfigurationName].extendsFrom(configurations.testRuntimeOnly.get())

dependencies {
	// webmvc, data-jpa, validation, springdoc, querydsl-jpa(테스트는 webmvc-test)는 common이 넘겨 준다 (common/build.gradle.kts)
	implementation(project(":common"))
	// 정산용 판매 내역의 결제 완료 ID를 압축 비트맵으로 주고받는다 (SoldEntriesFormat.ROARING, 부하 테스트 비교용)
	implementation("org.roaringbitmap:RoaringBitmap:1.3.0")

	// RestClient.Builder 자동 설정 (Boot 4에서 분리된 모듈). 어댑터가 이 빌더를 받아야 나가는 HTTP 요청에 Observation이 붙는다
	implementation("org.springframework.boot:spring-boot-starter-restclient")
	// 부하 테스트 측정용 지표(Micrometer). 웹으로는 기본값대로 /actuator/health만 열린다
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	// Actuator 지표를 Prometheus 형식(/actuator/prometheus)으로 내보낸다. 엔드포인트는 dev 프로필에서만 연다
	runtimeOnly("io.micrometer:micrometer-registry-prometheus")
	// 표 변경은 Flyway SQL(db/migration)로만 한다 (PR #265). MySQL 지원은 별도 모듈
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.flywaydb:flyway-mysql")
	implementation("org.springframework.boot:spring-boot-starter-kafka") // kafka (대회 취소 이벤트 수신)

	developmentOnly("org.springframework.boot:spring-boot-devtools") // dev-tools
	// App 실행시 compose.yml 인프라 자동 실행 (bootRun/IDE 실행에만 포함, 운영 jar에서는 제외)
	developmentOnly("org.springframework.boot:spring-boot-docker-compose")

	runtimeOnly("com.h2database:h2")
	runtimeOnly("com.mysql:mysql-connector-j")

	testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
	testImplementation("org.springframework.boot:spring-boot-starter-kafka-test")
	testImplementation("org.springframework.boot:spring-boot-micrometer-metrics-test") // @AutoConfigureMetrics (테스트는 지표 내보내기가 기본으로 꺼져 있다)
	testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1") // 패키지 의존 방향 규칙 (PayoutArchitectureTest)
	testImplementation("org.openjdk.jol:jol-core:0.17") // 대사 비교 방식(집합 · 비트맵)의 메모리 크기 측정 (EntryDifferMemoryTest)
	testImplementation(testFixtures(project(":common"))) // GlobalConfigTestExecutionListener (테스트마다 EventPublisher 재설정)
	add(integrationTest.implementationConfigurationName, project(":cash-service"))
	testImplementation("org.springframework.boot:spring-boot-testcontainers") // @ServiceConnection
	testImplementation("org.testcontainers:testcontainers-mysql") // 잠금에 기대는 동시성은 진짜 MySQL로 확인한다 (BUK-242)

	// Spring REST Docs: 컨트롤러 테스트가 통과할 때만 API 문서 스니펫이 만들어진다
	testImplementation("org.springframework.boot:spring-boot-restdocs") // @AutoConfigureRestDocs (Boot 4에서 분리된 모듈)
	testImplementation("org.springframework.restdocs:spring-restdocs-mockmvc")
	asciidoctorExt("org.springframework.restdocs:spring-restdocs-asciidoctor")

	// QueryDSL Q클래스 생성기 (querydsl-jpa는 common이 넘겨 준다. 처리기는 전달되지 않아 모듈마다 적는다)
	val querydslVersion = dependencyManagement.importedProperties["querydsl.version"]
	annotationProcessor("com.querydsl:querydsl-apt:${querydslVersion}:jakarta")
	annotationProcessor("jakarta.annotation:jakarta.annotation-api")
	annotationProcessor("jakarta.persistence:jakarta.persistence-api")
}

// QueryDSL Q클래스 생성 위치 (javac가 같은 컴파일 단계에서 함께 컴파일하므로 sourceSets 등록은 하지 않는다)
val querydslDir = layout.buildDirectory.dir("generated/querydsl")

tasks.compileJava {
	options.generatedSourceOutputDirectory = querydslDir
}

tasks.clean {
	delete(querydslDir)
}

// REST Docs: test → asciidoctor(src/docs/asciidoc → HTML) 순서로 이어지고, -PwithDocs를 주면 bootJar가 HTML을 static/docs로 넣는다
val snippetsDir = layout.buildDirectory.dir("generated-snippets")

tasks.test {
	outputs.dir(snippetsDir)
}

tasks.named<ProcessResources>(integrationTest.processResourcesTaskName) {
	// 캐시 클래스패스는 지급 재시도 검증에서만 쓴다. 일반 정산 테스트의 Flyway SQL과 섞지 않는다
	from("src/test/resources") {
		include("application-test.yaml")
	}
	val cashDir = project(":cash-service").layout.projectDirectory
	from(cashDir.dir("src/main/resources")) {
		include("application.yaml")
		into("payout-cash-test")
	}
	from(cashDir.dir("src/test/resources")) {
		include("application-test.yaml")
		into("payout-cash-test")
	}
}

val payoutIntegrationTest = tasks.register<Test>("payoutIntegrationTest") {
	description = "정산과 캐시의 지급 재시도 계약을 검증한다"
	testClassesDirs = integrationTest.output.classesDirs
	classpath = integrationTest.runtimeClasspath
	shouldRunAfter(tasks.test)
}
tasks.check {
	dependsOn(payoutIntegrationTest)
}

// 플러그인 기본값(AsciidoctorJ 2.x)은 REST Docs 4의 확장과 메서드 모양이 달라 AbstractMethodError가 난다
// REST Docs 4는 AsciidoctorJ 3.x 기준으로 만들어졌으므로 엔진 버전을 맞춘다
asciidoctorj {
	setVersion("3.0.0")
}

tasks.asciidoctor {
	inputs.dir(snippetsDir)
	configurations(asciidoctorExt.name)
	dependsOn(tasks.test)
	baseDirFollowsSourceFile()
}

// CI의 build는 테스트를 이미 돌리므로 문서도 함께 만들어, 깨진 문서를 CI에서 잡는다 (Docker가 부르는 bootJar와는 상관없다)
tasks.build {
	dependsOn(tasks.asciidoctor)
}

// 문서는 -PwithDocs를 줄 때만 jar에 넣는다 (예: ./gradlew :payout-service:bootJar -PwithDocs)
// 늘 넣으면 bootJar → asciidoctor → test로 이어져 Docker 이미지를 만들 때마다 테스트가 다시 돈다
// from(tasks.asciidoctor...)도 asciidoctor 의존을 자동으로 만들므로 dependsOn과 함께 조건 안에 둔다
val withDocs = providers.gradleProperty("withDocs").isPresent

tasks.bootJar {
	if (withDocs) {
		// 실행 중인 앱의 /docs/index.html에서 문서를 볼 수 있다
		dependsOn(tasks.asciidoctor)
		from(tasks.asciidoctor.map { it.outputDir }) {
			into("static/docs")
		}
	}
}

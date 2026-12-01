plugins {
    // Без версии: KGP 2.4.21 уже на build classpath (через compose-плагин);
    // повторное подключение ломает resolution ("unknown version" конфликт).
    id("org.jetbrains.kotlin.jvm")
    alias(libs.plugins.pitest)
}

// Чистая JVM-логика (без Android): домен + pure-помощники из data. Границы и
// направление зависимостей — как в AGENTS.md §3; модуль просто изолирует их для
// unit-тестов и мутационного гейта (PIT не поддерживает AGP-модули).
// Пакеты data.*-помощников сохранены — переезд физический, слой не менялся.

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}

pitest {
    pitestVersion.set(libs.versions.pitest.get())
    targetClasses.set(listOf("com.teleprompterpro.*"))
    targetTests.set(listOf("com.teleprompterpro.*Test"))
    // JUnit4 определяется из test classpath (у 1.19.0 нет свойства junitTestPlugin).
    // Стандартный Kotlin-фильтр: проверки null, overflow-бросания инлайновых
    // коллекций и closeFinally из use{} генерируются компилятором, это не логика исходника.
    avoidCallsTo.set(
        listOf(
            "kotlin.jvm.internal.Intrinsics",
            "kotlin.collections.CollectionsKt",
            "kotlin.io.CloseableKt",
        ),
    )
    outputFormats.set(setOf("XML", "HTML"))
    // Порог поднимать только после разбора выживших; никогда вниз ради зелёного цвета.
    mutationThreshold.set(85)
}

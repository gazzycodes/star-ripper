plugins { kotlin("jvm") }
val gdx = property("gdxVersion")
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    api("com.badlogicgames.gdx:gdx:$gdx")
    api("com.badlogicgames.gdx:gdx-freetype:$gdx")
    testImplementation("junit:junit:4.13.2")
}
tasks.withType<Test> { maxParallelForks = 3 }

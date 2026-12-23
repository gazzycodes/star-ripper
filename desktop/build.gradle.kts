plugins { kotlin("jvm"); application }
val gdx = property("gdxVersion")
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
sourceSets["main"].resources.srcDir(rootProject.file("assets"))
dependencies {
    implementation(project(":core"))
    implementation("com.badlogicgames.gdx:gdx-backend-lwjgl3:$gdx")
    implementation("com.badlogicgames.gdx:gdx-platform:$gdx:natives-desktop")
    implementation("com.badlogicgames.gdx:gdx-freetype-platform:$gdx:natives-desktop")
}
application { mainClass.set("com.uruj.starripper.desktop.MainKt") }
tasks.named<JavaExec>("run") { workingDir = rootProject.projectDir; standardInput = System.`in` }
tasks.register("printCp") { val cp = sourceSets["main"].runtimeClasspath; doLast { println(cp.asPath) } }

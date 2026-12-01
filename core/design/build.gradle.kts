plugins {
    id("circolo.android.compose")
}

// Deck assets have a single source (decks/ at the root): here they are copied into the package under assets/decks/,
// without the working files.
abstract class DeckAssetsTask @Inject constructor(private val files: FileSystemOperations) : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val decks: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun copy() {
        files.sync {
            from(decks) {
                exclude("**/checksums.json")
            }
            into(output.dir("decks"))
        }
    }
}

android {
    namespace = "io.github.lwb89dev.circolo.design"
}

androidComponents {
    onVariants { variant ->
        val task = tasks.register<DeckAssetsTask>("deckAssets${variant.name.replaceFirstChar(Char::uppercase)}") {
            decks.set(rootProject.layout.projectDirectory.dir("decks"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(task, DeckAssetsTask::output)
    }
}

dependencies {
    api(project(":core:cards"))
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.androidx.test.ext.junit)
}

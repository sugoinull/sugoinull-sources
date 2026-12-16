apply(from = "repositories.gradle.kts")

include(":core")

File(rootDir, "src").listFiles()?.filter { it.isDirectory && it.name != "build" }?.forEach { langDir ->
    langDir.listFiles()?.filter { it.isDirectory && it.name != "build" }?.forEach { extDir ->
        include("src:${langDir.name}:${extDir.name}")
    }
}

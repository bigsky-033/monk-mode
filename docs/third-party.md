# Files and libraries from other projects

## Files

These files in this repository come from other projects. Everything else was made for this one:

| Files | From | License |
|---|---|---|
| `android/gradlew`, `android/gradlew.bat`, `android/gradle/wrapper/gradle-wrapper.jar` | [Gradle](https://github.com/gradle/gradle) | Apache 2.0. Each file contains its notice |
| `android/app/licenses/androidx.datastore.*` | [Protocol Buffers](https://github.com/protocolbuffers/protobuf) | BSD. The copyright line of the license |
| `android/app/licenses/org.jetbrains.kotlin.*` | [ThreeTenBp](https://github.com/ThreeTen/threetenbp) | BSD. The text of the license |
| `android/app/licenses/org.jetbrains.kotlinx.kotlinx-coroutines-*` | [kotlinx.coroutines 1.11.0](https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/license/NOTICE.txt) | Apache 2.0. The notice |
| `android/app/licenses/org.jetbrains.kotlinx.kotlinx-serialization-*` | [kotlinx.serialization 1.13.0](https://github.com/Kotlin/kotlinx.serialization/blob/v1.13.0/license/NOTICE.txt) | Apache 2.0. The notice |
| `android/app/licenses/org.jetbrains.kotlinx.atomicfu-*` | [atomicfu 0.28.0](https://github.com/Kotlin/kotlinx-atomicfu/blob/0.28.0/license/NOTICE.txt) | Apache 2.0. The notice |

## Libraries

The libraries are not in this repository. The build downloads them and packs them into the app, which lists them with their license texts under Settings > Open source licenses. SQLite comes with one of them, and is in the public domain.

A library in the app, also one that another library brings along, must be under Apache 2.0, MIT, BSD or ISC, or in the public domain. If it has several licenses, this counts for each of them. The build fails for every other license, which would need the owner's approval. A library that lets us choose between licenses is named in `android/app/build.gradle.kts`, with the one we take. Tools and test libraries are not in the app, so any open source license is fine for them.

The build also fails when the app contains a file that comes from no library, such as a downloaded jar, because nothing says which license it has.

The build also fails when a library does not contain the text that its license asks to pass on. Then copy the text from the project of the library into `android/app/licenses`.

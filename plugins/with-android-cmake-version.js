// Expo config plugin: build Android native code with a newer CMake.
//
// Why: the default CMake (3.22.1) bundles ninja 1.10, which cannot handle Windows paths longer than
// 260 characters. React Native Firebase + gesture-handler codegen produce object-file paths of ~340
// characters, so Windows builds fail with "Filename longer than 260 characters". CMake 3.31 bundles
// ninja 1.12, which supports long paths (Windows "LongPathsEnabled" must also be on).
// Gradle does not download it: install it first with `sdkmanager "cmake;3.31.6"` (or Android Studio >
// SDK Manager > SDK Tools > CMake), otherwise the build fails with CXX1300 "CMake '3.31.6' was not found".
const { withAppBuildGradle } = require('expo/config-plugins');

const CMAKE_VERSION = '3.31.6';
const MARKER = '// with-android-cmake-version';

module.exports = function withAndroidCmakeVersion(config) {
  // Only Windows needs this. Linux build servers (EAS) do not have this CMake version installed.
  if (process.platform !== 'win32') return config;
  return withAppBuildGradle(config, (cfg) => {
    if (cfg.modResults.language !== 'groovy' || cfg.modResults.contents.includes(MARKER)) return cfg;
    cfg.modResults.contents = cfg.modResults.contents.replace(
      /^android\s*\{/m,
      `android {\n    ${MARKER}\n    externalNativeBuild {\n        cmake {\n            version "${CMAKE_VERSION}"\n        }\n    }\n`,
    );
    return cfg;
  });
};

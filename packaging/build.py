"""Build the native package on the destination OS. Run with Python 3.10+."""
import hashlib
import os
import plistlib
import platform
from pathlib import Path
import shutil
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
NAME = "FamilyBudget"
VERSION = "1.0.0"
MAC = sys.platform == "darwin"
arch = platform.machine().lower()
if MAC and arch == "arm64":
    classifier, tag, extension = "mac-aarch64", "macOS-arm64", "dmg"
elif sys.platform == "win32" and arch in ("amd64", "x86_64"):
    classifier, tag, extension = "win", "Windows-x64", "msi"
else:
    raise SystemExit("Use macOS arm64 or Windows x64 with a matching JDK 25.")
os.chdir(ROOT)
target = ROOT / "target"
stage = target / "input"
image = target / "image"
dist = target / "dist"


def run(*args):
    subprocess.run([str(a) for a in args], check=True)


def single(folder, pattern):
    matches = list(folder.glob(pattern))
    if len(matches) != 1:
        raise RuntimeError(f"Expected exactly one {pattern}: {matches}")
    return matches[0]


maven = shutil.which("mvn")
if not maven:
    raise SystemExit("Maven is required to build the installer.")
run(maven, "-B", "clean", "package",
    "org.apache.maven.plugins:maven-dependency-plugin:3.11.0:copy-dependencies",
    "-DincludeScope=runtime")
for folder in (stage / "fx", image, dist):
    folder.mkdir(parents=True)
# Copy only the application and the five libraries required at runtime.
jar = single(target, "family-budget-*.jar")
with zipfile.ZipFile(jar) as archive:
    for path in archive.namelist():
        if path.endswith("/") or path.startswith("META-INF/"):
            continue
        if path in {"schema.sql", "css/budget.css", "fxml/main-view.fxml"}:
            continue
        if not (path.startswith("com/familybudget/") and path.endswith(".class")
                and "/qa/" not in path and "Test" not in path):
            raise RuntimeError("Unexpected JAR entry: " + path)
shutil.copyfile(jar, stage / "FamilyBudget.jar")
lib = target / "dependency"
shutil.copyfile(single(lib, "sqlite-jdbc-*.jar"), stage / "sqlite-jdbc.jar")
for mod in ("base", "graphics", "controls", "fxml"):
    src = single(lib, f"javafx-{mod}-*-{classifier}.jar")
    shutil.copyfile(src, stage / "fx" / src.name)

notices = ROOT / "packaging" / "legal"
for notice in ("NOTICE.txt", "javafx/LICENSE", "javafx/ADDITIONAL_LICENSE_INFO",
               "javafx/ASSEMBLY_EXCEPTION", "javafx/jpeg_fx.md", "javafx/mesa3d.md",
               "javafx/pipewire.md"):
    dest = stage / "legal" / notice
    dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(notices / notice, dest)

common = ["--name", NAME, "--app-version", VERSION, "--vendor", NAME,
          "--description", "FamilyBudget", "--copyright", "FamilyBudget"]
icon = ROOT / "packaging" / ("FamilyBudget.icns" if MAC else "FamilyBudget.ico")
run("jpackage", "--type", "app-image", *common, "--dest", image,
    "--input", stage, "--main-jar", "FamilyBudget.jar",
    "--main-class", "com.familybudget.app.MainApp", "--icon", icon,
    "--add-modules", "java.desktop,java.sql.rowset,java.scripting,java.prefs,jdk.unsupported,jdk.localedata,jdk.charsets,jdk.crypto.ec",
    "--java-options", "--module-path=$APPDIR/fx",
    "--java-options", "--add-modules=javafx.controls,javafx.fxml",
    "--java-options", "--enable-native-access=javafx.graphics,ALL-UNNAMED",
    *(["--mac-package-identifier", "com.familybudget.desktop"] if MAC else []))

package = dist / f"{NAME}-{VERSION}-{tag}.{extension}"
if MAC:
    app = image / (NAME + ".app")
    plist = app / "Contents" / "Info.plist"
    info = plistlib.loads(plist.read_bytes())
    info.pop("NSMicrophoneUsageDescription", None)
    info["LSApplicationCategoryType"] = "public.app-category.finance"
    plist.write_bytes(plistlib.dumps(info))
    run("codesign", "--force", "--deep", "--sign", "-", "--timestamp=none", app)
    run("codesign", "--verify", "--deep", "--strict", app)
    (image / "Applications").symlink_to("/Applications", target_is_directory=True)
    try:
        run("hdiutil", "create", "-volname", NAME, "-fs", "HFS+", "-format", "UDZO",
            "-srcfolder", image, package)
    finally:
        (image / "Applications").unlink()
    run("hdiutil", "verify", package)
else:
    run("jpackage", "--type", "msi", *common, "--app-image", image / NAME,
        "--dest", dist, "--win-per-user-install", "--win-shortcut", "--win-menu",
        "--win-menu-group", NAME, "--win-upgrade-uuid", "66749fad-0622-4581-9ffe-83b776ff6a1e")
    installer = single(dist, "*.msi")
    if installer != package:
        installer.rename(package)
digest = hashlib.sha256(package.read_bytes()).hexdigest()
package.with_suffix(package.suffix + ".sha256").write_text(
    f"{digest}  {package.name}\n", encoding="ascii", newline="\n")
print(package, digest)

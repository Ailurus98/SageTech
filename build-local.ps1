$sdk="$env:LOCALAPPDATA/Android/Sdk"
./build.ps1 -SdkRoot $sdk
if(!$?){exit 1}
& "$sdk/build-tools/36.0.0/apksigner.bat" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out "$env:LOCALAPPDATA/ScrollanaBuild/Scrollana.apk" "$env:LOCALAPPDATA/ScrollanaBuild/Scrollana-unsigned.apk"
if($LASTEXITCODE){exit 1}
Copy-Item "$env:LOCALAPPDATA/ScrollanaBuild/Scrollana.apk" build -Force

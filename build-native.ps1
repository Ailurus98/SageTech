param([Parameter(Mandatory)][string]$Destination)
$ErrorActionPreference="Stop"
$targets = @{
    "arm64-v8a"="aarch64-linux-android"
    "armeabi-v7a"="armv7-linux-androideabi"
    "x86_64"="x86_64-linux-android"
    "x86"="i686-linux-android"
}
$cache=Join-Path $env:LOCALAPPDATA "ScrollanaBuild/rust"
foreach($abi in $targets.Keys){
    $triple=$targets[$abi]
    & cargo rustc --manifest-path "$PSScriptRoot/native/Cargo.toml" --target-dir $cache --release --locked --target $triple -- -C linker=rust-lld -C linker-flavor=ld.lld -C link-arg=-z -C link-arg=max-page-size=16384 -C link-arg=--no-undefined -C link-arg=-soname=libscrollana.so
    if($LASTEXITCODE){throw "Rust build failed for $abi"}
    New-Item -ItemType Directory -Force "$Destination/$abi" | Out-Null
    Copy-Item "$cache/$triple/release/libscrollana.so" "$Destination/$abi" -Force
}

# Builds the downloadable ASR language packs (teleprompter-asr-<lang>.zip) from the
# official sherpa-onnx model releases and prints size+sha256 for AsrPackManifest.kt.
#
# Sources (download + extract once into C:\TEMP\opencode\asr, sha256-checked against
# the GitHub release asset digest via the API):
#   ru - streaming-zipformer-small-ru-vosk-int8-2025-08-16 (previously shipped in assets/asr)
#   en - streaming-zipformer-en-kroko-2025-08-06
#   es - streaming-zipformer-es-kroko-2025-08-06
#   fr - streaming-zipformer-fr-kroko-2025-08-06
#   de - streaming-zipformer-de-kroko-2025-08-06
#   zh - streaming-zipformer-zh-14M-2023-02-23
#
# Files are renamed to canonical names inside the zip (int8 variant preferred);
# the app (AsrPackStore) unpacks exactly these names.
#
# Publish (once per pack rebuild):
#   gh release create asr-models-v1 dist\asr\*.zip --repo wtfsoftware/teleprompter-pro \
#     --title "ASR language packs v1" --notes "Streaming zipformer models for Teleprompter Pro"
# Then pin printed size/sha256 in AsrPackManifest.kt.

$ErrorActionPreference = 'Stop'
$src = 'C:\TEMP\opencode\asr'
$out = Join-Path $PSScriptRoot '..\dist\asr'
New-Item -ItemType Directory -Force -Path $out | Out-Null

$languages = @(
    @{ lang = 'ru'; dir = 'ru' },
    @{ lang = 'en'; dir = 'unpacked-sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06\sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06' },
    @{ lang = 'es'; dir = 'unpacked-sherpa-onnx-streaming-zipformer-es-kroko-2025-08-06\sherpa-onnx-streaming-zipformer-es-kroko-2025-08-06' },
    @{ lang = 'fr'; dir = 'unpacked-sherpa-onnx-streaming-zipformer-fr-kroko-2025-08-06\sherpa-onnx-streaming-zipformer-fr-kroko-2025-08-06' },
    @{ lang = 'de'; dir = 'unpacked-sherpa-onnx-streaming-zipformer-de-kroko-2025-08-06\sherpa-onnx-streaming-zipformer-de-kroko-2025-08-06' },
    @{ lang = 'zh'; dir = 'unpacked-sherpa-onnx-streaming-zipformer-zh-14M-2023-02-23\sherpa-onnx-streaming-zipformer-zh-14M-2023-02-23' }
)

foreach ($entry in $languages) {
    $lang = $entry.lang
    $modelDir = Join-Path $src $entry.dir
    if (-not (Test-Path $modelDir)) { Write-Output "SKIP $lang (no $modelDir)"; continue }
    $stage = Join-Path $env:TEMP ("asr-pack-" + $lang)
    Remove-Item $stage -Recurse -Force -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force -Path $stage | Out-Null

    # int8 preferred, fp32 fallback; names canonicalized for the app
    # (sources vary: encoder.onnx / encoder.int8.onnx / encoder-epoch-99-avg-1.int8.onnx).
    foreach ($base in 'encoder', 'decoder', 'joiner') {
        $int8 = Get-ChildItem $modelDir -Filter ($base + '*.int8.onnx') | Select-Object -First 1
        $fp = Get-ChildItem $modelDir -Filter ($base + '*.onnx') |
            Where-Object { $_.Name -notlike '*int8*' } | Select-Object -First 1
        $pick = if ($int8) { $int8.FullName } elseif ($fp) { $fp.FullName } else { $null }
        if (-not $pick) { throw "$lang missing $base.onnx in $modelDir" }
        Copy-Item $pick (Join-Path $stage ($base + '.onnx'))
    }
    Copy-Item (Join-Path $modelDir 'tokens.txt') (Join-Path $stage 'tokens.txt')
    $bpe = Join-Path $modelDir 'bpe.model'
    if (Test-Path $bpe) { Copy-Item $bpe (Join-Path $stage 'bpe.model') }

    $zip = Join-Path $out ("teleprompter-asr-" + $lang + ".zip")
    Compress-Archive -Path (Join-Path $stage '*') -DestinationPath $zip -CompressionLevel Optimal -Force
    $hash = (Get-FileHash $zip -Algorithm SHA256).Hash.ToLower()
    $size = (Get-Item $zip).Length
    Write-Output ("PACK {0} size={1} sha256={2}" -f $lang, $size, $hash)
    Remove-Item $stage -Recurse -Force
}

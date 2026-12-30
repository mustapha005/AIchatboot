$envFile = Join-Path $PSScriptRoot ".env"
Get-Content $envFile | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith("#") -and $line.Contains("=")) {
        $key, $value = $line -split "=", 2
        if ($value -ne "") {
            Set-Item -Path "env:$key" -Value $value
        }
    }
}
Set-Location (Join-Path $PSScriptRoot "backend")
# MYSQL_PASSWORD is empty (XAMPP default root has no password). Windows deletes
# env vars set to "", so pass it as a Spring command-line arg instead, which
# takes precedence over the application.yml default of "root". Embeddings are
# explicitly disabled (provider=none) since the configured key is for Gemini
# chat, not an embeddings-compatible API -> RAG search runs lexical-only.
mvn spring-boot:run "-Dspring-boot.run.arguments=--spring.datasource.password= --app.embeddings.provider=none"

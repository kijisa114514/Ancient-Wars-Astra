# PowerShell 7
param([string]$OutFile='astra-handbook.html')
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot
$head=@"
<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>古代战争2：阿斯特拉 · 项目说明书</title>
<style>
*{box-sizing:border-box}html{scroll-padding-top:72px}body{margin:0;background:#f6f3ea;color:#233531;font:16px/1.84 system-ui,"Microsoft YaHei",sans-serif}
header{background:#173d39;color:#fff9e5;padding:52px max(6vw,24px);border-bottom:5px solid #b9904d}header strong{display:block;font:700 clamp(29px,5vw,50px)/1.45 serif;margin:12px 0}
small{color:#e8cb90;letter-spacing:.12em}nav{position:sticky;top:0;background:#fffdf7;box-shadow:0 2px 6px #16292118;overflow:auto;white-space:nowrap;padding:12px 5vw}nav a{margin-right:22px;font-weight:650}
main{max-width:1040px;padding:20px 24px 72px;margin:auto}a{color:#14635d;text-underline-offset:4px}h1{font:700 28px/1.5 serif;margin-top:50px;color:#164841}h2{font-size:23px;margin-top:36px;border-bottom:2px solid #c6b085}h3{color:#885526}li{margin:.48em 0}
table{border-collapse:collapse;width:100%;background:#fffdf7;font-size:15px}th,td{padding:9px 13px;border:1px solid #ded8c7;text-align:left;vertical-align:top;overflow-wrap:anywhere}th{background:#1f4a43;color:white}tr:nth-child(even){background:#eeeee2}code{font-size:.9em;color:#7d401a;overflow-wrap:anywhere}pre{overflow:auto;background:#ede8dc;padding:16px}input{width:min(490px,100%);padding:12px;border:1px solid #8fa59b;border-radius:5px;background:white;font-size:16px;margin-bottom:14px}output{padding:10px}#recipes td:first-child{width:25%}#recipes td:nth-child(2){width:27%}
@media(max-width:630px){table{display:block;overflow:auto}td,th{min-width:96px}main{padding:14px}nav{font-size:14px}}
@media print{body{background:white;font-size:10pt}header{padding:16px}nav,input,output{display:none}th,header,small{color:#162921;background:white}h1{break-before:page}h2,h3{break-after:avoid}tr{break-inside:avoid}table{font-size:9pt}a{text-decoration:none;color:inherit}tr[hidden]{display:table-row}}
</style>
<header><small>ASTRA　 /　 项目说明书　 ·　 0.1.0</small><strong>古代战争2：阿斯特拉</strong>Minecraft Java 1.21.1　 ·　 NeoForge 21.1.268</header>
<nav><a href="#start">开局</a><a href="#economy">经营</a><a href="#army">军团</a><a href="#siege">攻防</a><a href="#air">航空</a><a href="#faq">排错</a><a href="#recipes">配方查询</a><a href="#maintenance">开发与维护</a><a href="#about">项目与许可</a></nav><main>
"@
$body=foreach($part in 'guide','recipes','maintenance','about'){
    $path=if($part -eq 'about'){'README.md'}else{"docs/$part.md"}
    $html=(ConvertFrom-Markdown -Path (Join-Path $root $path)).Html
    $html=$html -replace ' id="section[^"]*"',''
    $html=$html -replace 'href="(\.\./)?README.md"','href="#about"'
    $html=$html -replace 'href="(?:docs/)?(?:guide|maintenance|recipes)\.md#','href="#'
    $html=$html -replace 'href="(?:docs/)?(guide|maintenance|recipes)\.md"','href="#$1"'
    $html=$html -replace 'href="(?:\.\./)?(src/|tools/)','href="https://github.com/kijisa114514/Ancient-Wars-Astra/blob/main/$1'
    if($part -eq 'recipes'){
        $html=$html.Replace('</h1>','</h1><input type="search" id="filter" aria-label="查找配方" placeholder="输入中文名、物品 ID 或材料 ID"><output id="count"></output>')
    }
    '<section id="'+$part+'">'+$html+'</section>'
}
$tail=@"
</main><script>
const rows=[...document.querySelectorAll('#recipes tbody tr')],box=document.getElementById('filter');
function search(){let n=0;const q=box.value.trim().toLowerCase();for(const row of rows){row.hidden=!row.textContent.toLowerCase().includes(q);if(!row.hidden)n++}document.getElementById('count').value=n+' / '+rows.length+' 份配方'}
box.addEventListener('input',search);search()
</script></html>
"@
Set-Content -LiteralPath $OutFile -Value (@($head)+$body+@($tail)) -Encoding utf8NoBOM

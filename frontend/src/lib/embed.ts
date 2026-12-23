// Скрипт подключается после load, чтобы медленный сервер ОКО не задерживал загрузку сайта.
export function embedSnippet(src: string, attrs: [string, string][]): string {
  // '<' → \x3c, чтобы значение не могло закрыть тег </script>.
  const q = (v: string) => `'${v.replace(/\\/g, '\\\\').replace(/'/g, "\\'").replace(/</g, '\\x3c')}'`;
  return [
    '<!-- ОКО ТПУ: виджет оценки -->',
    '<script>',
    '  (function (d, w) {',
    "    var s = d.createElement('script');",
    `    s.src = ${q(src)};`,
    '    s.async = true;',
    ...attrs.map(([k, v]) => `    s.setAttribute(${q(k)}, ${q(v)});`),
    "    w.addEventListener('load', function () { d.body.appendChild(s); });",
    '  })(document, window);',
    '</script>',
  ].join('\n');
}

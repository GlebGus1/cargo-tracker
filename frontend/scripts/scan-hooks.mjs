/**
 * Скрипт-помощник для разработчика: ищет нарушение «правил хуков» React —
 * вызовы useXxx(), стоящие ПОСЛЕ раннего return на верхнем уровне компонента.
 *
 * Запуск: node scripts/scan-hooks.mjs
 * (Это не замена ESLint, а быстрая страховка, если eslint ещё не настроен.)
 */
import { readdirSync, readFileSync, statSync } from 'node:fs';
import { join, relative } from 'node:path';

const SRC = new URL('../src', import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1');

const FUNC_RE =
  /^(?:export\s+)?(?:default\s+)?(?:async\s+)?function\s+([A-Z][A-Za-z0-9_]*)|^(?:export\s+)?(?:const|let)\s+([A-Z][A-Za-z0-9_]*)\s*(?::[^=]*)?=\s*(?:React\.)?(?:forwardRef\(\s*)?(?:\([^)]*\)|[A-Za-z0-9_]+)\s*(?::[^=]*)?=>/;
const HOOK_RE = /\buse[A-Z][A-Za-z0-9_]*\s*\(/;
const RETURN_RE = /^return\b/;

const indent = (line) => line.length - line.trimStart().length;

/** Возвращает строки блока { ... }, открывающегося на строке startLine. */
function collectBlock(lines, startLine, startIndent) {
  const out = [];
  let depth = 0;
  let j = startLine;
  for (; j < lines.length; j += 1) {
    depth += (lines[j].match(/\{/g) || []).length;
    depth -= (lines[j].match(/\}/g) || []).length;
    out.push(lines[j]);
    if (depth <= 0 && indent(lines[j]) <= startIndent) break;
  }
  out.endLine = j;
  return out;
}

function walk(dir, out = []) {
  for (const entry of readdirSync(dir)) {
    const full = join(dir, entry);
    if (statSync(full).isDirectory()) walk(full, out);
    else if (entry.endsWith('.tsx')) out.push(full);
  }
  return out;
}

let problems = 0;
for (const file of walk(SRC)) {
  const lines = readFileSync(file, 'utf8').split('\n');
  for (let i = 0; i < lines.length; i += 1) {
    const m = FUNC_RE.exec(lines[i]);
    if (!m) continue;
    const name = m[1] || m[2];
    const base = indent(lines[i]);
    let end = lines.length;
    for (let j = i + 1; j < lines.length; j += 1) {
      const line = lines[j];
      if (!line.trim()) continue;
      if (indent(line) <= base && !/^[)}\]];?$/.test(line.trim())) {
        end = j;
        break;
      }
    }
    let firstReturn = -1;
    for (let j = i + 1; j < end; j += 1) {
      const line = lines[j].trim();
      if (indent(lines[j]) !== base + 2) continue;
      // Прямой ранний выход: `return ...` на верхнем уровне тела компонента.
      if (RETURN_RE.test(line)) {
        firstReturn = j;
        break;
      }
      // Условный выход: `if (...) { ... return ... }` — хук после него тоже условный.
      if (/^if\s*\(/.test(line)) {
        const block = collectBlock(lines, j, base + 2);
        if (block.slice(0, block.length - 1).some((l) => RETURN_RE.test(l.trim()))) {
          firstReturn = j;
          break;
        }
        j = block.endLine;
      }
    }
    if (firstReturn < 0) continue;
    for (let j = firstReturn + 1; j < end; j += 1) {
      const line = lines[j];
      if (indent(line) === base + 2 && HOOK_RE.test(line) && !line.trim().startsWith('//')) {
        problems += 1;
        console.log(
          `${relative(SRC, file)}: компонент "${name}" — хук на строке ${j + 1} после return на строке ${firstReturn + 1}`,
        );
        console.log(`    ${line.trim()}`);
        break;
      }
    }
    i = end - 1;
  }
}
console.log(problems === 0 ? 'Нарушений правил хуков не найдено.' : `Всего подозрений: ${problems}`);

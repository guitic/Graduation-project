/**
 * 设计系统守门检查。
 *
 * 存在的理由：规范写进文档、令牌也改了，但组件层没跟着执行——
 * 字号散成 22 档、圆角用了 11 种、引用了从没定义过的 --mc-success。
 * 靠人眼逐页复查挡不住这类回归，所以做成构建前必过的一道检查。
 *
 * 检查三项：
 *  1. var(--*) 引用的变量必须有定义（运行时注入的变量走白名单）
 *  2. font-size 只取字号阶梯里的 7 个值
 *  3. border-radius 只取令牌 + 50% + 2px 微标记
 *
 * 用法：node scripts/check-design-tokens.mjs
 */
import { readdirSync, readFileSync } from 'node:fs'
import { join, relative } from 'node:path'

const SRC = 'src'

/** 字号阶梯：与 styles/index.css 的 --fs-* 保持一致 */
const FONT_SCALE = new Set(['12px', '13px', '14px', '16px', '20px', '24px', '32px'])

/** 圆角：三档令牌 + 圆形 + 8px 以下装饰条的微标记 */
const RADIUS_OK = new Set([
  'var(--mc-radius)',
  'var(--mc-radius-sm)',
  'var(--mc-radius-pill)',
  '50%',
  '2px'
])

/** 运行时由 JS 注入、不可能出现在样式表里的变量 */
const RUNTIME_VARS = new Set(['--kpi-cols'])

const files = []
;(function walk(dir) {
  for (const e of readdirSync(dir, { withFileTypes: true })) {
    const p = join(dir, e.name)
    if (e.isDirectory()) walk(p)
    else if (/\.(vue|css)$/.test(e.name)) files.push(p)
  }
})(SRC)

/**
 * 去掉注释再扫。
 * 注释里经常出现 "原来是 var(--mc-surface)" 这种说明，
 * 不剥掉就会被当成真实引用，检查会一直报假阳性。
 */
function stripComments(s) {
  return s
    .replace(/\/\*[\s\S]*?\*\//g, '') // /* ... */
    .replace(/<!--[\s\S]*?-->/g, '') // <!-- ... -->
    .replace(/(^|\s)\/\/[^\n]*/g, '$1') // 行首或空格后的 //
}

const defined = new Set()
const used = new Map() // var -> 首次出现的文件

for (const f of files) {
  const s = stripComments(readFileSync(f, 'utf8'))
  for (const m of s.matchAll(/(--[\w-]+)\s*:/g)) defined.add(m[1])
  for (const m of s.matchAll(/var\(\s*(--[\w-]+)/g)) {
    if (!used.has(m[1])) used.set(m[1], relative('.', f))
  }
}

const errors = []

// 1. 未定义变量
for (const [name, file] of used) {
  if (!defined.has(name) && !RUNTIME_VARS.has(name)) {
    errors.push(`未定义的 CSS 变量 ${name}（${file}）`)
  }
}

// 2/3. 字号与圆角取值
for (const f of files) {
  const s = stripComments(readFileSync(f, 'utf8'))
  for (const m of s.matchAll(/font-size:\s*([^;}"'\n]+)/g)) {
    const v = m[1].trim()
    if (v.startsWith('var(')) continue // 用令牌的一律放行
    if (!FONT_SCALE.has(v)) errors.push(`字号越界 ${v}（${relative('.', f)}）`)
  }
  for (const m of s.matchAll(/border-radius:\s*([^;}"'\n]+)/g)) {
    const v = m[1].trim()
    if (!RADIUS_OK.has(v)) errors.push(`圆角越界 ${v}（${relative('.', f)}）`)
  }
}

if (errors.length) {
  console.error(`\n✗ 设计令牌检查未通过，共 ${errors.length} 处：\n`)
  for (const e of errors) console.error('  · ' + e)
  console.error('\n字号阶梯见 src/styles/index.css 的 --fs-*，圆角见 --mc-radius-*。\n')
  process.exit(1)
}

console.log(
  `✓ 设计令牌检查通过：变量 ${used.size} 个全部有定义，字号 7 档，圆角 3 档 + 微标记`
)

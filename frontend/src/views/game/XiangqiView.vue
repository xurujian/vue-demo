<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'

const board = ref([])
const selected = ref(null)
const legalMoves = ref([])
const turn = ref('red')
const mode = ref('ai')
const difficulty = ref('medium')
const history = ref([])
const thinking = ref(false)
const gameOver = ref(false)
const statusText = ref('红方先行')

const difficulties = {
  easy: { name: '简单', depth: 1 },
  medium: { name: '困难', depth: 2 },
  master: { name: '大师', depth: 3 }
}

const values = { king: 10000, adviser: 20, elephant: 24, horse: 45, chariot: 90, cannon: 48, pawn: 12 }

function piece(type, color) {
  return { type, color }
}

function initialBoard() {
  const state = Array.from({ length: 10 }, () => Array(9).fill(null))
  state[0] = [piece('chariot', 'black'), piece('horse', 'black'), piece('elephant', 'black'), piece('adviser', 'black'), piece('king', 'black'), piece('adviser', 'black'), piece('elephant', 'black'), piece('horse', 'black'), piece('chariot', 'black')]
  state[2][1] = piece('cannon', 'black')
  state[2][7] = piece('cannon', 'black')
  for (let column = 0; column < 9; column += 2) state[3][column] = piece('pawn', 'black')
  state[9] = [piece('chariot', 'red'), piece('horse', 'red'), piece('elephant', 'red'), piece('adviser', 'red'), piece('king', 'red'), piece('adviser', 'red'), piece('elephant', 'red'), piece('horse', 'red'), piece('chariot', 'red')]
  state[7][1] = piece('cannon', 'red')
  state[7][7] = piece('cannon', 'red')
  for (let column = 0; column < 9; column += 2) state[6][column] = piece('pawn', 'red')
  return state
}

function cloneState(state) {
  return state.map((row) => row.map((item) => item ? { ...item } : null))
}

const turnName = computed(() => turn.value === 'red' ? '红方' : '黑方')
const pvpTurnHint = computed(() => mode.value === 'pvp'
  ? `轮到${turnName.value}操作，请点击己方棋子`
  : statusText.value)

function resetGame() {
  board.value = initialBoard()
  selected.value = null
  legalMoves.value = []
  turn.value = 'red'
  history.value = []
  thinking.value = false
  gameOver.value = false
  statusText.value = '红方先行'
}

function pieceName(item) {
  if (!item) return ''
  const names = item.color === 'red'
    ? { king: '帅', adviser: '仕', elephant: '相', horse: '马', chariot: '车', cannon: '炮', pawn: '兵' }
    : { king: '将', adviser: '士', elephant: '象', horse: '马', chariot: '车', cannon: '炮', pawn: '卒' }
  return names[item.type]
}

function opposite(color) {
  return color === 'red' ? 'black' : 'red'
}

function inBounds(row, column) {
  return row >= 0 && row < 10 && column >= 0 && column < 9
}

function addMove(state, moves, row, column, color) {
  if (!inBounds(row, column)) return
  const target = state[row][column]
  if (!target || target.color !== color) moves.push({ row, column })
}

function getMoves(state, row, column) {
  const item = state[row][column]
  if (!item) return []
  const moves = []
  const color = item.color

  if (item.type === 'king') {
    for (const [dr, dc] of [[-1, 0], [1, 0], [0, -1], [0, 1]]) {
      const nr = row + dr
      const nc = column + dc
      if (nr >= (color === 'red' ? 7 : 0) && nr <= (color === 'red' ? 9 : 2) && nc >= 3 && nc <= 5) {
        addMove(state, moves, nr, nc, color)
      }
    }
  }

  if (item.type === 'adviser') {
    for (const [dr, dc] of [[-1, -1], [-1, 1], [1, -1], [1, 1]]) {
      const nr = row + dr
      const nc = column + dc
      if (nr >= (color === 'red' ? 7 : 0) && nr <= (color === 'red' ? 9 : 2) && nc >= 3 && nc <= 5) {
        addMove(state, moves, nr, nc, color)
      }
    }
  }

  if (item.type === 'elephant') {
    for (const [dr, dc] of [[-2, -2], [-2, 2], [2, -2], [2, 2]]) {
      const nr = row + dr
      const nc = column + dc
      const lr = row + dr / 2
      const lc = column + dc / 2
      if (inBounds(nr, nc) && nr >= (color === 'red' ? 5 : 0) && nr <= (color === 'red' ? 9 : 4) && !state[lr][lc]) {
        addMove(state, moves, nr, nc, color)
      }
    }
  }

  if (item.type === 'horse') {
    const legs = [[-2, -1, -1, 0], [-2, 1, -1, 0], [2, -1, 1, 0], [2, 1, 1, 0], [-1, -2, 0, -1], [-1, 2, 0, 1], [1, -2, 0, -1], [1, 2, 0, 1]]
    for (const [dr, dc, lr, lc] of legs) {
      const legRow = row + lr
      const legColumn = column + lc
      if (inBounds(legRow, legColumn) && !state[legRow][legColumn]) addMove(state, moves, row + dr, column + dc, color)
    }
  }

  if (item.type === 'chariot') {
    for (const [dr, dc] of [[-1, 0], [1, 0], [0, -1], [0, 1]]) {
      let nr = row + dr
      let nc = column + dc
      while (inBounds(nr, nc)) {
        const target = state[nr][nc]
        if (!target) moves.push({ row: nr, column: nc })
        else {
          if (target.color !== color) moves.push({ row: nr, column: nc })
          break
        }
        nr += dr
        nc += dc
      }
    }
  }

  if (item.type === 'cannon') {
    for (const [dr, dc] of [[-1, 0], [1, 0], [0, -1], [0, 1]]) {
      let nr = row + dr
      let nc = column + dc
      let mounted = false
      while (inBounds(nr, nc)) {
        const target = state[nr][nc]
        if (!mounted) {
          if (!target) moves.push({ row: nr, column: nc })
          else mounted = true
        } else {
          if (target) {
            if (target.color !== color) moves.push({ row: nr, column: nc })
            break
          }
        }
        nr += dr
        nc += dc
      }
    }
  }

  if (item.type === 'pawn') {
    const forward = color === 'red' ? -1 : 1
    addMove(state, moves, row + forward, column, color)
    const crossed = color === 'red' ? row <= 4 : row >= 5
    if (crossed) {
      addMove(state, moves, row, column - 1, color)
      addMove(state, moves, row, column + 1, color)
    }
  }

  return moves
}

function isLegalMove(row, column) {
  return legalMoves.value.some((move) => move.row === row && move.column === column)
}

function isSelected(row, column) {
  return selected.value?.row === row && selected.value?.column === column
}

function onCellClick(row, column) {
  if (gameOver.value || thinking.value) return
  if (mode.value === 'ai' && turn.value === 'black') return

  if (selected.value && isLegalMove(row, column)) {
    makeMove(selected.value.row, selected.value.column, row, column)
    return
  }

  const item = board.value[row][column]
  if (item && item.color === turn.value) {
    selected.value = { row, column }
    legalMoves.value = getMoves(board.value, row, column)
  } else {
    selected.value = null
    legalMoves.value = []
  }
}

function makeMove(fromRow, fromColumn, toRow, toColumn) {
  const state = cloneState(board.value)
  history.value.push({ state: cloneState(board.value), turn: turn.value })
  const captured = state[toRow][toColumn]
  state[toRow][toColumn] = state[fromRow][fromColumn]
  state[fromRow][fromColumn] = null
  board.value = state
  selected.value = null
  legalMoves.value = []

  if (captured?.type === 'king') {
    gameOver.value = true
    statusText.value = `${turn.value === 'red' ? '红方' : '黑方'}获胜`
    return
  }

  turn.value = opposite(turn.value)
  statusText.value = turn.value === 'red' ? '红方走棋' : '黑方走棋'

  if (mode.value === 'ai' && turn.value === 'black') {
    thinking.value = true
    statusText.value = '电脑思考中'
    setTimeout(aiMove, difficulties[difficulty.value].depth === 3 ? 650 : 420)
  }
}

function undoMove() {
  if (!history.value.length || thinking.value) return
  let previous = history.value.pop()
  board.value = cloneState(previous.state)
  turn.value = previous.turn
  if (mode.value === 'ai' && history.value.length) {
    previous = history.value.pop()
    if (previous) {
      board.value = cloneState(previous.state)
      turn.value = previous.turn
    }
  }
  gameOver.value = false
  selected.value = null
  legalMoves.value = []
  statusText.value = turn.value === 'red' ? '红方走棋' : '黑方走棋'
}

function allMoves(state, color) {
  const moves = []
  for (let row = 0; row < 10; row += 1) {
    for (let column = 0; column < 9; column += 1) {
      if (state[row][column]?.color !== color) continue
      for (const target of getMoves(state, row, column)) {
        moves.push({ fromRow: row, fromColumn: column, toRow: target.row, toColumn: target.column })
      }
    }
  }
  return moves
}

function applyMove(state, move) {
  const next = cloneState(state)
  next[move.toRow][move.toColumn] = next[move.fromRow][move.fromColumn]
  next[move.fromRow][move.fromColumn] = null
  return next
}

function evaluate(state) {
  let score = 0
  for (let row = 0; row < 10; row += 1) {
    for (let column = 0; column < 9; column += 1) {
      const item = state[row][column]
      if (!item) continue
      let value = values[item.type]
      if (item.type === 'pawn') value += item.color === 'black' ? row * 2 : (9 - row) * 2
      score += item.color === 'black' ? value : -value
    }
  }
  return score
}

function minimax(state, depth, alpha, beta, maximizing) {
  if (depth <= 0) return evaluate(state)
  const color = maximizing ? 'black' : 'red'
  const moves = allMoves(state, color)
  if (!moves.length) return maximizing ? -100000 : 100000

  if (maximizing) {
    let best = -Infinity
    for (const move of moves) {
      best = Math.max(best, minimax(applyMove(state, move), depth - 1, alpha, beta, false))
      alpha = Math.max(alpha, best)
      if (beta <= alpha) break
    }
    return best
  }
  let best = Infinity
  for (const move of moves) {
    best = Math.min(best, minimax(applyMove(state, move), depth - 1, alpha, beta, true))
    beta = Math.min(beta, best)
    if (beta <= alpha) break
  }
  return best
}

function aiMove() {
  if (gameOver.value || turn.value !== 'black') {
    thinking.value = false
    return
  }
  let moves = allMoves(board.value, 'black')
  if (!moves.length) {
    thinking.value = false
    gameOver.value = true
    statusText.value = '红方获胜'
    return
  }

  if (difficulty.value === 'easy') {
    const captures = moves.filter((move) => board.value[move.toRow][move.toColumn])
    moves = captures.length && Math.random() > 0.35 ? captures : moves
  } else {
    moves.sort((a, b) => {
      const captureA = board.value[a.toRow][a.toColumn]?.type ? values[board.value[a.toRow][a.toColumn].type] : 0
      const captureB = board.value[b.toRow][b.toColumn]?.type ? values[board.value[b.toRow][b.toColumn].type] : 0
      return captureB - captureA
    })
  }

  let chosen = moves[0]
  let best = -Infinity
  const depth = difficulties[difficulty.value].depth
  for (const move of moves) {
    const next = applyMove(board.value, move)
    const score = difficulty.value === 'easy'
      ? evaluate(next) + Math.random() * 40
      : minimax(next, depth - 1, -Infinity, Infinity, false)
    if (score > best) {
      best = score
      chosen = move
    }
  }

  thinking.value = false
  makeMove(chosen.fromRow, chosen.fromColumn, chosen.toRow, chosen.toColumn)
}

function changeMode(nextMode) {
  mode.value = nextMode
  resetGame()
}

function changeDifficulty(nextDifficulty) {
  difficulty.value = nextDifficulty
  resetGame()
}

onBeforeUnmount(() => {})
resetGame()

const boardCells = computed(() => board.value.flatMap((row, rowIndex) => row.map((item, columnIndex) => ({ item, row: rowIndex, column: columnIndex }))))
</script>

<template>
  <div class="xiangqi-page">
    <header class="xiangqi-header">
      <div>
        <p>楚河汉界</p>
        <h1>象棋对局</h1>
      </div>
      <button class="reset-button" @click="resetGame">重新开局</button>
    </header>

    <main class="xiangqi-layout">
      <section class="board-panel">
        <div class="player-bar top" :class="{ active: turn === 'black' }">
          <div class="avatar black">黑</div>
          <div><span>{{ mode === 'ai' ? '电脑' : '黑方玩家' }}</span><small>{{ turn === 'black' ? (mode === 'pvp' ? '轮到黑方操作' : '正在走棋') : '等待中' }}</small></div>
        </div>

        <div class="xiangqi-board">
          <span class="river river-text left">楚 河</span>
          <span class="river river-text right">汉 界</span>
          <button
            v-for="cell in boardCells"
            :key="`${cell.row}-${cell.column}`"
            class="board-cell"
            :class="{ selected: isSelected(cell.row, cell.column), legal: isLegalMove(cell.row, cell.column) }"
            :style="{ gridRow: cell.row + 1, gridColumn: cell.column + 1 }"
            @click="onCellClick(cell.row, cell.column)"
          >
            <span v-if="cell.item" class="piece" :class="cell.item.color">
              {{ pieceName(cell.item) }}
            </span>
          </button>
        </div>

        <div class="player-bar bottom" :class="{ active: turn === 'red' }">
          <div class="avatar red">红</div>
          <div><span>{{ mode === 'ai' ? '玩家' : '红方玩家' }}</span><small>{{ turn === 'red' ? (mode === 'pvp' ? '轮到红方操作' : '轮到走棋') : '等待中' }}</small></div>
        </div>
      </section>

      <aside class="xiangqi-panel">
        <div class="status-card"><span>对局状态</span><strong>{{ pvpTurnHint }}</strong></div>

        <div class="panel-title">对战模式</div>
        <div class="mode-grid">
          <button :class="{ active: mode === 'ai' }" @click="changeMode('ai')">人机对战</button>
          <button :class="{ active: mode === 'pvp' }" @click="changeMode('pvp')">人人对战</button>
        </div>

        <template v-if="mode === 'ai'">
          <div class="panel-title">人机难度</div>
          <div class="difficulty-grid">
            <button
              v-for="(item, key) in difficulties"
              :key="key"
              :class="{ active: difficulty === key }"
              @click="changeDifficulty(key)"
            >{{ item.name }}</button>
          </div>
        </template>

        <button class="undo-button" :disabled="!history.length || thinking" @click="undoMove">悔棋</button>

        <div class="rule-tip"><b>规则提示</b><p>{{ mode === 'pvp' ? '红方和黑方轮流在同一棋盘操作己方棋子，先吃掉对方帅/将获胜。' : '红方在下方先行。电脑执黑，点击己方棋子后再点击目标格。' }}</p></div>
      </aside>
    </main>
  </div>
</template>

<style scoped>
.xiangqi-page { min-height: calc(100vh - 124px); padding: 20px; background: radial-gradient(circle at 18% 12%, rgba(194,160,96,.10), transparent 24%), linear-gradient(135deg,#251e18,#3a3025 58%,#171411); color:#eee6d4; border-radius:8px; }
.xiangqi-header { max-width:760px; margin:0 auto 14px; display:flex; align-items:end; justify-content:space-between; }
.xiangqi-header p { margin:0 0 3px; color:#aaa096; font-size:12px; letter-spacing:2px; }
.xiangqi-header h1 { margin:0; font-family:Georgia,'Times New Roman','Songti SC',serif; font-size:32px; letter-spacing:5px; }
.reset-button { height:38px; padding:0 14px; border:1px solid #d2b66f; border-radius:4px; background:#d2b66f; color:#201b16; font-weight:700; cursor:pointer; }
.xiangqi-layout { max-width:760px; margin:0 auto; display:grid; grid-template-columns:500px 220px; gap:14px; }
.board-panel,.xiangqi-panel { border:1px solid rgba(210,182,111,.14); background:rgba(11,12,12,.72); border-radius:6px; }
.board-panel { padding:12px; }
.xiangqi-panel { padding:14px; }
.player-bar { height:48px; display:flex; align-items:center; gap:8px; }
.player-bar.top { border-bottom:1px solid rgba(210,182,111,.10); }
.player-bar.active { background: rgba(210,182,111,.08); }
.player-bar.active .avatar { box-shadow: 0 0 12px rgba(210,182,111,.38); }
.player-bar.bottom { border-top:1px solid rgba(210,182,111,.10); }
.player-bar div:last-child { display:flex; flex-direction:column; gap:3px; }
.player-bar span { font-size:13px; }
.player-bar small { color:#9d978d; font-size:11px; }
.avatar { width:34px;height:34px;display:grid;place-items:center;border-radius:50%;border:2px solid #d6c18d;font-weight:800; }
.avatar.red { color:#d86456;background:#f1dfb5; }
.avatar.black { color:#2a2926;background:#aaa58f; }
.xiangqi-board { position:relative; width:450px; height:500px; margin:8px auto; display:grid; grid-template-columns:repeat(9,50px); grid-template-rows:repeat(10,50px); background:linear-gradient(135deg,#dfc48e,#cfae72); border:5px solid #745a39; }
.xiangqi-board::before { content:''; position:absolute; inset:25px 25px 25px 25px; pointer-events:none; background: linear-gradient(to right, transparent 24.1%, #7a5738 24.4%, #7a5738 24.8%, transparent 25.1%, transparent 49.1%, #7a5738 49.4%, #7a5738 49.8%, transparent 50.1%, transparent 74.1%, #7a5738 74.4%, #7a5738 74.8%, transparent 75.1%), repeating-linear-gradient(to bottom, transparent 0 47px,#7a5738 48px 49px,transparent 50px 99px); }
.board-cell { position:relative; z-index:2; width:50px;height:50px;padding:0;border:0;background:transparent;cursor:pointer; }
.board-cell.legal::after { content:''; position:absolute; width:14px;height:14px;left:18px;top:18px;border-radius:50%;background:rgba(42,119,86,.75); }
.board-cell.selected { background:rgba(255,244,170,.30); }
.piece { position:absolute; z-index:3; width:42px;height:42px;left:4px;top:4px;display:grid;place-items:center;border-radius:50%;border:3px solid #9a7049;box-shadow:0 3px 5px rgba(65,43,25,.35),inset 0 0 0 2px rgba(255,248,218,.38);font-family:Georgia,'Times New Roman','Songti SC',serif;font-size:23px;font-weight:800; }
.piece.red { color:#9f2f29;background:#f4dfb2; }
.piece.black { color:#262725;background:#b4ad94; }
.river-text { position:absolute; z-index:1; top:225px;color:rgba(92,66,42,.38);font-family:Georgia,'Times New Roman','Songti SC',serif;font-size:22px;letter-spacing:8px; }
.river-text.left { left:95px; }.river-text.right { right:82px; }
.status-card { min-height:68px;display:flex;flex-direction:column;justify-content:center;gap:5px;border-bottom:1px solid rgba(210,182,111,.10); }
.status-card span { color:#9d978d;font-size:12px; }.status-card strong { color:#dbc37f; }
.panel-title { height:38px;display:flex;align-items:center;color:#9d978d;font-size:13px; }
.mode-grid,.difficulty-grid { display:grid;grid-template-columns:1fr 1fr;gap:6px; }
.difficulty-grid { grid-template-columns:repeat(3,1fr); }
.mode-grid button,.difficulty-grid button { height:38px;border:1px solid #62584b;border-radius:4px;background:#302922;color:#d8d0bf;cursor:pointer; }
.mode-grid button.active,.difficulty-grid button.active { border-color:#d2b66f;background:#4a4031;color:#ead99f; }
.undo-button { width:100%;height:40px;margin-top:12px;border:1px solid #9a7049;border-radius:4px;background:#4a3325;color:#ead99f;cursor:pointer; }
.undo-button:disabled { opacity:.45;cursor:default; }
.rule-tip { margin-top:14px;padding-top:12px;border-top:1px solid rgba(210,182,111,.10);color:#aaa096;font-size:12px;line-height:1.7; }.rule-tip b { color:#d2b66f; }.rule-tip p { margin:5px 0 0; }
@media (max-width:760px) { .xiangqi-layout { grid-template-columns:500px 220px; overflow-x:auto; } }
@media (max-width:520px) { .xiangqi-page{padding:10px}.xiangqi-header h1{font-size:25px}.xiangqi-layout{grid-template-columns:500px 220px} }
</style>

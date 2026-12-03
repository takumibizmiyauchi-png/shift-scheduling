(function () {
	'use strict';
	const table = document.getElementById('shift-table');
	if (!table) return;
	const csrfHeader = table.dataset.csrfHeader;
	const csrf = table.dataset.csrf;
	const types = Array.from(document.querySelectorAll('.palette-btn[data-color]')).map(function (e) {
		return { id: e.dataset.id, name: e.dataset.name, color: e.dataset.color };
	});
	const order = [''].concat(types.map(function (t) { return t.id; }));
	const messageBox = document.getElementById('shift-message');
	const statusBadge = document.getElementById('shift-status');

	function typeOf(id) {
		return types.find(function (t) { return t.id === id; });
	}

	function next(current, direction) {
		let i = order.indexOf(current);
		if (i < 0) i = 0;
		return order[(i + direction + order.length) % order.length];
	}

	function render(cell, id) {
		const t = typeOf(id);
		cell.dataset.type = id;
		cell.textContent = t ? t.name : '';
		cell.style.background = t ? t.color : '';
		cell.style.color = t ? '#fff' : '';
	}

	function showMessage(text) {
		messageBox.textContent = text;
		messageBox.hidden = !text;
	}

	function send(cell, id) {
		const body = new URLSearchParams();
		body.set('employeeId', cell.dataset.employee);
		body.set('date', cell.dataset.date);
		body.set('shiftTypeId', id);
		const headers = { 'Content-Type': 'application/x-www-form-urlencoded' };
		headers[csrfHeader] = csrf;
		cell.classList.add('cell-saving');
		return fetch(table.dataset.endpoint || '/admin/shifts/cell', { method: 'POST', headers: headers, body: body })
			.then(function (res) {
				return res.json().catch(function () { return {}; }).then(function (json) {
					if (!res.ok || !json.ok) throw new Error(json.message || '保存に失敗しました(' + res.status + ')');
					return json;
				});
			})
			.then(function (json) {
				cell.classList.remove('cell-error');
				delete cell.dataset.pending;
				cell.removeAttribute('title');
				if (json.needReconfirm && statusBadge) {
					statusBadge.className = 'badge badge-danger';
					statusBadge.textContent = '確定後に変更あり(再確定が必要)';
				}
				if (!document.querySelector('.cell-error')) showMessage('');
			})
			.catch(function (err) {
				cell.classList.add('cell-error');
				cell.dataset.pending = id;
				cell.title = err.message + ' — Enter で再試行';
				showMessage('保存できないセルがあります(赤枠)。そのセルで Enter を押すと再試行します。 ' + err.message);
			})
			.finally(function () {
				cell.classList.remove('cell-saving');
			});
	}

	// 保存は全体で1件ずつ順番に行う(まとめて変更しても同時更新で衝突しない)
	let queue = Promise.resolve();
	function enqueue(cell, id) {
		queue = queue.then(function () { return send(cell, id); });
	}

	// ---- 操作モード ----
	let mode = 'single';      // 'single'(1マスずつ) / 'multi'(複数選択)
	let brush = null;         // 1マスずつモードで選んでおく勤務形態('' は空白に戻す、null は未選択)
	const selected = new Set();
	const hint = document.getElementById('tool-hint');
	const multiTools = document.getElementById('multi-tools');
	const selectionCount = document.getElementById('selection-count');
	const paletteButtons = Array.from(document.querySelectorAll('.palette-btn'));

	function nameOf(id) {
		return id === '' ? '空白' : (typeOf(id) || { name: '' }).name;
	}

	function refreshTools() {
		table.classList.toggle('multi-mode', mode === 'multi');
		multiTools.hidden = mode !== 'multi';
		document.querySelectorAll('.mode-btn').forEach(function (b) {
			b.classList.toggle('is-active', b.dataset.mode === mode);
		});
		paletteButtons.forEach(function (b) {
			b.classList.toggle('is-active', mode === 'single' && brush !== null && b.dataset.id === brush);
		});
		selectionCount.textContent = selected.size + 'マス選択中';
		if (mode === 'multi') {
			hint.textContent = 'マスを押す(またはなぞる)と選べます。日付の見出しで列ごと、従業員名で行ごとに選べます。選んだら、下の勤務形態ボタンを押すとまとめて変わります。';
		} else if (brush !== null) {
			hint.textContent = '「' + nameOf(brush) + '」を選択中です。マスを1回押すとその勤務形態になります。同じボタンをもう一度押すと解除します。';
		} else {
			hint.textContent = '勤務形態のボタンを先に選ぶと、マスを1回押すだけで変更できます。選ばない場合は、マスを押す(Enter)たびに順番に切り替わります(Shift+Enter で逆順)。切り替えるたびに自動で保存します。';
		}
	}

	function setMode(m) {
		mode = m;
		if (m === 'multi') brush = null; else clearSelection();
		refreshTools();
	}

	function setCell(cell, id) {
		if ((cell.dataset.type || '') === id) return;
		render(cell, id);
		enqueue(cell, id);
	}

	function toggleSelect(cell, on) {
		const want = on === undefined ? !selected.has(cell) : on;
		if (want) selected.add(cell); else selected.delete(cell);
		cell.classList.toggle('cell-selected', want);
	}

	function clearSelection() {
		selected.forEach(function (c) { c.classList.remove('cell-selected'); });
		selected.clear();
		refreshTools();
	}

	// 列(日付)・行(従業員)をまとめて選ぶ。すべて選択済みなら全部外す
	function toggleGroup(cells) {
		const allOn = cells.length > 0 && cells.every(function (c) { return selected.has(c); });
		cells.forEach(function (c) { toggleSelect(c, !allOn); });
		refreshTools();
	}

	paletteButtons.forEach(function (b) {
		b.addEventListener('click', function () {
			const id = b.dataset.id;
			if (mode === 'multi') {
				if (selected.size === 0) { showMessage('先に変更するマスを選んでください。'); return; }
				showMessage('');
				selected.forEach(function (c) { setCell(c, id); });
				clearSelection();
			} else {
				brush = brush === id ? null : id;
				refreshTools();
			}
		});
	});
	document.querySelectorAll('.mode-btn').forEach(function (b) {
		b.addEventListener('click', function () { setMode(b.dataset.mode); });
	});
	document.getElementById('clear-selection').addEventListener('click', clearSelection);

	table.addEventListener('click', function (e) {
		if (mode !== 'multi') return;
		const col = e.target.closest('th.pick-col');
		if (col) {
			toggleGroup(Array.from(table.querySelectorAll('td.cell[data-date="' + col.dataset.date + '"]')));
			return;
		}
		const row = e.target.closest('th.pick-row');
		if (row) {
			toggleGroup(Array.from(table.querySelectorAll('td.cell[data-employee="' + row.dataset.employee + '"]')));
		}
	});

	// マウスでなぞって選ぶ
	let dragging = false;
	let dragOn = true;
	table.addEventListener('mousedown', function (e) {
		const cell = e.target.closest('td.cell');
		if (mode !== 'multi' || !cell || e.button !== 0) return;
		dragging = true;
		dragOn = !selected.has(cell);
		toggleSelect(cell, dragOn);
		refreshTools();
		e.preventDefault();
	});
	table.addEventListener('mouseover', function (e) {
		const cell = e.target.closest('td.cell');
		if (!dragging || !cell) return;
		toggleSelect(cell, dragOn);
		refreshTools();
	});
	document.addEventListener('mouseup', function () { dragging = false; });

	function activate(cell, direction) {
		if (mode === 'multi') return;
		if (cell.classList.contains('cell-error') && direction > 0 && cell.dataset.pending !== undefined) {
			enqueue(cell, cell.dataset.pending);
			return;
		}
		if (brush !== null) {
			setCell(cell, brush);
			return;
		}
		const id = next(cell.dataset.type || '', direction);
		render(cell, id);
		enqueue(cell, id);
	}

	table.addEventListener('keydown', function (e) {
		const cell = e.target.closest('td.cell');
		if (!cell) return;
		if (mode === 'multi' && (e.key === 'Enter' || e.key === ' ')) {
			e.preventDefault();
			toggleSelect(cell);
			refreshTools();
			return;
		}
		if (e.key !== 'Enter') return;
		e.preventDefault();
		activate(cell, e.shiftKey ? -1 : 1);
	});
	table.addEventListener('click', function (e) {
		const cell = e.target.closest('td.cell');
		if (cell) activate(cell, 1);
	});
	refreshTools();

	const confirmButton = document.getElementById('confirm-button');
	confirmButton.addEventListener('click', function () {
		if (document.querySelector('.cell-error')) {
			alert('保存できていないセルがあります。先に再試行してください。');
			return;
		}
		const month = confirmButton.dataset.month;
		queue
			.then(function () {
				return fetch('/admin/shifts/check?month=' + encodeURIComponent(month), { credentials: 'same-origin' });
			})
			.then(function (res) { return res.json(); })
			.then(function (json) {
				const w = json.warnings || [];
				const text = w.length === 0
					? month + ' のシフトを確定します。よろしいですか?'
					: '次の休日不足があります(' + w.length + '件)。\n\n' + w.join('\n') + '\n\nこのまま確定しますか?(「キャンセル」で戻って直せます)';
				if (!confirm(text)) return;
				const headers = { 'Content-Type': 'application/x-www-form-urlencoded' };
				headers[csrfHeader] = csrf;
				return fetch('/admin/shifts/confirm', { method: 'POST', headers: headers, body: 'month=' + encodeURIComponent(month) })
					.then(function (res) {
						if (!res.ok) throw new Error('確定に失敗しました(' + res.status + ')');
						location.reload();
					});
			})
			.catch(function (err) { showMessage(err.message); });
	});
})();

// Melhorias progressivas: o site continua funcionando sem JavaScript.
(() => {
  const $ = (s, r = document) => r.querySelector(s), $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const el = (tag, props = {}, ...kids) => { const n = Object.assign(document.createElement(tag), props); n.append(...kids); return n; };
  const button = (text, cls, fn) => el('button', { type: 'button', className: cls, textContent: text, onclick: fn });
  const load = () => { try { return localStorage.getItem('sva-side'); } catch { return null; } };
  const save = v => { try { localStorage.setItem('sva-side', v); } catch {} };

  // lateral recolhível e menu do usuário
  const user = $('.nav-user'), chip = $('.chip-user');
  if (chip) {
    const toggle = button('«', 'side-toggle', () => { const off = document.body.classList.toggle('collapsed'); save(off ? '1' : ''); label(); });
    const label = () => { const off = document.body.classList.contains('collapsed'); toggle.textContent = off ? '»' : '«'; toggle.ariaLabel = off ? 'Expandir menu' : 'Recolher menu'; };
    if (load()) document.body.classList.add('collapsed');
    label(); $('.nav-inner').append(toggle);
    $$('.nav-links a').forEach(a => { a.title = a.textContent.replace(/\d+$/, ''); a.dataset.initial = a.title[0]; });
    const out = $('form', user);
    if (out) {
      const menu = el('details', { className: 'user-menu' }, el('summary', { ariaLabel: 'Menu do usuário' }, chip));
      const profile = $('.profile-link', user);
      menu.append(...[profile, out].filter(Boolean)); user.append(menu);
      addEventListener('keydown', e => { if (e.key === 'Escape') menu.open = false; });
      addEventListener('click', e => { if (!menu.contains(e.target)) menu.open = false; });
    }
  }

  // fechar avisos
  $$('.flash').forEach(f => f.append(button('×', 'flash-close', () => f.remove())));
  $$('.flash-close').forEach(b => b.ariaLabel = 'Fechar aviso');

  // atalhos de busca
  const bar = $('form.toolbar[action="/jobs"], .card.toolbar');
  if (bar && location.pathname === '/jobs') {
    bar.after(el('div', { className: 'cluster tight' }, ...[['Remoto', 'location'], ['Java', 'q'], ['React', 'q'], ['SQL', 'q']]
      .map(([t, k]) => el('a', { className: 'btn outline sm', textContent: t, href: `/jobs?${k}=${t}` }))));
  }

  // escolha do currículo em janela
  $$('.card-foot select[name=resume_id]').forEach(select => {
    const form = select.form, send = form && $('[type=submit], button:not([type])', form);
    if (!send) return;
    const box = el('dialog', { className: 'apply' });
    const open = button(send.textContent.trim(), send.className, () => box.showModal());
    send.before(open, box);
    send.textContent = 'Confirmar candidatura';
    box.append(el('h2', { textContent: 'Com qual currículo?' }), select, send, button('Cancelar', 'btn ghost', () => box.close()));
  });

  // busca nas conversas
  const convs = $$('.conv');
  if (convs.length) {
    const search = el('input', { type: 'text', placeholder: 'Buscar conversa', ariaLabel: 'Buscar conversa' });
    search.oninput = () => convs.forEach(c => c.hidden = !c.textContent.toLowerCase().includes(search.value.toLowerCase()));
    convs[0].before(search);
  }

  // habilidades como tags
  $$('input[name=skills_required], input[name=skills]').forEach(source => {
    let tags = source.value.split(',').map(t => t.trim()).filter(Boolean);
    const list = el('div', { className: 'cluster tight' });
    const entry = el('input', { type: 'text', id: source.id, placeholder: 'Digite e tecle Enter' });
    entry.setAttribute('list', 'skill-options');
    const options = el('datalist', { id: 'skill-options' }, ...['Java', 'Spring Boot', 'SQL', 'PostgreSQL', 'Docker', 'Git', 'JavaScript', 'React', 'Python', 'AWS'].map(value => el('option', { value })));
    const sync = () => { source.value = [...tags, entry.value.trim()].filter(Boolean).join(', '); source.dispatchEvent(new Event('input', { bubbles: true })); };
    const draw = () => list.replaceChildren(...tags.map((t, i) => button(t + ' ×', 'btn secondary sm', () => { tags.splice(i, 1); draw(); sync(); })));
    const add = () => { entry.value.split(',').map(t => t.trim()).filter(Boolean).forEach(t => { if (!tags.includes(t)) tags.push(t); }); entry.value = ''; draw(); sync(); };
    entry.onkeydown = e => { if (e.key === 'Enter' || e.key === ',') { e.preventDefault(); add(); } };
    entry.oninput = e => { e.stopPropagation(); sync(); };
    entry.onchange = add;
    source.type = 'hidden'; source.removeAttribute('id'); source.after(list, entry, options); draw();
  });

  // prévia da vaga
  const post = $('form[action="/post-job"]');
  if (post) {
    const title = el('h2'), sub = el('p', { className: 'muted small' }), skills = el('p', { className: 'small' });
    const value = n => post.elements[n]?.value.trim() || '';
    const update = () => {
      title.textContent = value('title') || 'Título da vaga';
      sub.textContent = [value('company') || 'Empresa', value('location'), value('salary_range')].filter(Boolean).join(' · ');
      skills.textContent = value('skills_required');
    };
    post.addEventListener('input', update); update();
    post.after(el('aside', { className: 'preview', ariaLabel: 'Prévia da vaga' }, el('p', { className: 'xs subtle', textContent: 'Prévia' }), title, sub, skills));
  }

  // minigráfico no indicador de candidaturas
  const values = $$('.chart .val').map(t => Number(t.textContent));
  const stat = $$('.stat').find(s => $('.stat-label', s)?.textContent === 'Candidaturas');
  if (stat && values.length > 1) {
    const max = Math.max(1, ...values);
    const points = values.map((v, i) => `${i * 100 / (values.length - 1)},${22 - v / max * 20}`).join(' ');
    stat.insertAdjacentHTML('beforeend', `<svg class="spark" viewBox="0 0 100 24" preserveAspectRatio="none" aria-hidden="true"><polyline points="${points}"/></svg>`);
  }

  // barra de carregamento entre páginas
  addEventListener('submit', e => { if (!e.defaultPrevented) document.body.classList.add('loading'); });
  addEventListener('click', e => {
    const a = e.target.closest('a[href^="/"]');
    if (a && !e.ctrlKey && !e.metaKey && !e.shiftKey && !e.defaultPrevented && !a.pathname.endsWith('/file')) document.body.classList.add('loading');
  });
  addEventListener('pageshow', () => document.body.classList.remove('loading'));
})();

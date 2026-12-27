// Busca só as mensagens novas, sem recarregar o quadro.
setInterval(async () => {
  try {
    const res = await fetch(location.href);
    if (!res.ok || res.redirected) return;
    const next = new DOMParser().parseFromString(await res.text(), 'text/html');
    const now = document.querySelector('.msgs'), fresh = next.querySelector('.msgs');
    if (now && fresh && now.innerHTML !== fresh.innerHTML) {
      now.innerHTML = fresh.innerHTML;
      const box = document.querySelector('.frame-scroll') || document.scrollingElement;
      box.scrollTop = box.scrollHeight;
    } else if (!now && fresh) location.reload();
  } catch {}
}, 5000);

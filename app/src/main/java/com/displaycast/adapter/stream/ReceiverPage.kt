package com.displaycast.adapter.stream

/**
 * The page served to whatever opens the cast URL -- a PC browser, a smart TV browser, another
 * tablet. Deliberately dependency-free and tiny: older TV browsers are unforgiving, so this sticks
 * to a plain `<img>` fed by the MJPEG endpoint rather than anything needing MSE or WebRTC.
 */
object ReceiverPage {

    fun html(): String = """
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Display Cast</title>
<style>
  html, body {
    margin: 0;
    padding: 0;
    height: 100%;
    background: #000;
    overflow: hidden;
  }
  body {
    display: flex;
    align-items: center;
    justify-content: center;
  }
  img {
    max-width: 100%;
    max-height: 100%;
    object-fit: contain;
    display: block;
  }
  #msg {
    position: absolute;
    color: #9aa4b2;
    font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
    font-size: 16px;
    text-align: center;
    padding: 0 24px;
  }
</style>
</head>
<body>
<div id="msg">Waiting for the phone screen&hellip;</div>
<img id="screen" alt="">
<script>
  var img = document.getElementById('screen');
  var msg = document.getElementById('msg');

  function connect() {
    // The cache-busting suffix matters: without it a browser reconnecting after a dropped
    // stream can serve the dead response out of cache instead of reopening the connection.
    img.src = '/stream?t=' + Date.now();
  }

  img.onload = function () { msg.style.display = 'none'; };
  img.onerror = function () {
    msg.style.display = 'block';
    msg.textContent = 'Reconnecting…';
    setTimeout(connect, 1000);
  };

  connect();
</script>
</body>
</html>
""".trimIndent()
}

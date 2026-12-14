# Pi Bluetooth Manager (Java 25)
A dependency-free Java HTTP server with a responsive browser UI. Requires working BlueZ and PipeWire/WirePlumber commands, a Java 25 JDK to build and Java 25 runtime to deploy. Use a Java distribution supporting your Pi CPU/OS architecture (`uname -m`, `getconf LONG_BIT`). Older ARMv6 Pi boards may not have a compatible Java 25 build.

## Build
`mvn clean package` with JAVA_HOME pointing to JDK 25. Or run `./build.sh` with JDK 25 (no Maven required). Both produce `target/bluetooth-manager-1.0.0.jar`.

## Run on Pi
Copy the JAR to the Pi as the same user that successfully runs wpctl and bluetoothctl. Set a unique password:
```
read -rsp 'Password (12+ characters): ' PI_BT_PASSWORD; echo
export PI_BT_PASSWORD
java -jar bluetooth-manager-1.0.0.jar
```
Open http://PI_IP:8080 in Android Chrome, username admin. HTTP Basic authentication is NOT encrypted: use only on a trusted isolated LAN, or set PI_BT_BIND=127.0.0.1 and deploy an HTTPS reverse proxy. Never forward port 8080 to the Internet. PI_BT_PORT defaults to 8080. No arbitrary shell execution or CORS enabled. POSTs require a custom header to mitigate browser CSRF.

## Service
Copy JAR to ~/bluetooth-manager.jar and systemd/bluetooth-manager.service to ~/.config/systemd/user/ (create directory first). Create ~/.config/pi-bluetooth-manager.env with `PI_BT_PASSWORD=your-unique-long-password` (use a random alphanumeric password) and chmod 600 on the file. Edit ExecStart if Java 25 is not /usr/bin/java.
```
sudo loginctl enable-linger "$USER"
systemctl --user daemon-reload
systemctl --user enable --now bluetooth-manager
journalctl --user -u bluetooth-manager -f
```
Do not run as root. If wpctl fails at boot, check the user PipeWire and WirePlumber services and session policy.

## REST API
All responses JSON. HTTP Basic admin/password. GET endpoints: /api/bluetooth/status, /api/bluetooth/devices, /api/audio/status, /api/audio/volume. POST endpoints use text/plain bodies and X-Pi-Control: 1. Bluetooth: /api/bluetooth/scan (empty), /power (on/off), /pair, /connect, /disconnect, /trust, /remove (MAC; each under /api/bluetooth). Audio: /api/audio/default (numeric current sink ID), /api/audio/volume (0–100), /api/audio/mute (0/1). Example:
```
curl -u admin http://PI_IP:8080/api/bluetooth/devices
curl -u admin -H 'X-Pi-Control: 1' -H 'Content-Type: text/plain' --data '50' http://PI_IP:8080/api/audio/volume
```
Pair/connect attempts automatic Bluetooth sink selection by matching MAC in wpctl inspect. If not found, choose output manually. Default changes may not move already-playing streams. No changes to engine configuration. Pairing supports Just Works speakers, not PIN entry or confirmation workflows. Scan uses a timed bluetoothctl process; unpaired devices may expire from BlueZ cache, so pair promptly. Device and sink parsing depends on CLI output format. Scan may include non-audio devices. Operations are serialized and UI waits for completion. No persistent reconnection policy beyond BlueZ/WirePlumber defaults.

## Validation
Source is targeted to Java 25, uses standard APIs also available in Java 21. Local compile/smoke test uses Java 21 because JDK 25 and Pi hardware are unavailable in the authoring environment. Test on your Pi before production use.

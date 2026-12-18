#!/usr/bin/env python3
"""Expose an emulator Hub's Remote listener to the LAN, so a real-phone Remote can dial it.

An emulator sits behind QEMU's NAT: nothing on the Wi-Fi can reach it and its NSD advert never
leaves it (ADR-0010). This reads the Hub's port from logcat, adds an `emu redir` to the host's
loopback, and relays <lan-ip>:<public-port> to it. Type the printed address into the debug build's
Settings -> "Hub address, host:port" on the Remote, then scan the Hub's pairing code.
"""

import argparse
import asyncio
import re
import signal
import socket
import subprocess
import sys
from functools import partial


def log(msg: str) -> None:
    print(msg, file=sys.stderr, flush=True)


def adb(serial: str, *args: str) -> str:
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, check=True).stdout


def emu(serial: str, *args: str) -> None:
    out = adb(serial, "emu", *args)
    if any(line.startswith("KO") for line in out.splitlines()):
        sys.exit(f"adb emu {' '.join(args)} failed: {out.strip()}")


def free_loopback_port() -> int:
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def pick_emulator(serial: str | None) -> str:
    if serial:
        return serial
    out = subprocess.run(["adb", "devices"], capture_output=True, text=True, check=True).stdout
    emulators = [line.split()[0] for line in out.splitlines() if line.startswith("emulator-") and "device" in line]
    if len(emulators) != 1:
        sys.exit(f"Expected one running emulator, found {emulators or 'none'}; pass --serial")
    return emulators[0]


def hub_port(serial: str) -> int:
    out = adb(serial, "logcat", "-d", "-s", "MountedCameraLink")
    ports = re.findall(r"Listening on port (\d+)", out)
    if not ports:
        sys.exit("No 'Listening on port' in logcat: open the Hub screen on the emulator first")
    return int(ports[-1])


def lan_ip() -> str:
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
        s.connect(("192.0.2.1", 9))
        return s.getsockname()[0]


async def pipe(reader: asyncio.StreamReader, writer: asyncio.StreamWriter) -> None:
    try:
        while data := await reader.read(65536):
            writer.write(data)
            await writer.drain()
    except ConnectionError:
        pass
    finally:
        writer.close()


async def handle(redir_port: int, client_r, client_w) -> None:
    peer = client_w.get_extra_info("peername")
    log(f"connection from {peer[0]}:{peer[1]}")
    try:
        hub_r, hub_w = await asyncio.open_connection("127.0.0.1", redir_port)
    except OSError as e:
        log(f"  cannot reach the emulator redirect on 127.0.0.1:{redir_port}: {e}")
        client_w.close()
        return
    await asyncio.gather(pipe(client_r, hub_w), pipe(hub_r, client_w))
    log(f"closed {peer[0]}:{peer[1]}")


async def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--serial", help="emulator serial, when more than one runs")
    parser.add_argument("--port", type=int, default=47001, help="the port the Remote dials")
    args = parser.parse_args()

    serial = pick_emulator(args.serial)
    port = hub_port(serial)
    log(f"Hub on {serial} listens on {port}")
    redir_port = free_loopback_port()
    emu(serial, "redir", "add", f"tcp:{redir_port}:{port}")
    log(f"emu redir 127.0.0.1:{redir_port} -> emulator:{port}")

    try:
        server = await asyncio.start_server(partial(handle, redir_port), "0.0.0.0", args.port)
        log(f"\nOn the Remote, type this Hub address:  {lan_ip()}:{args.port}")
        log("If nothing connects, the firewall may block it:  sudo ufw allow " + str(args.port) + "/tcp")
        log("Ctrl-C (or SIGTERM) to stop. A new Hub screen means a new port: run this again.\n")
        async with server:
            await server.serve_forever()
    finally:
        emu(serial, "redir", "del", f"tcp:{redir_port}")


if __name__ == "__main__":
    signal.signal(signal.SIGTERM, signal.default_int_handler)
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        pass

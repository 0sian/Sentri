#!/usr/bin/env python3
"""Wake-on-LAN relay: repeats a magic packet received over a VPN as a broadcast on the home LAN.

Run it on an always-on machine at home. Only packets for a MAC given with --mac are repeated.
Standard library only.
"""
import argparse
import socket
import time


def parse_mac(text):
    raw = bytes.fromhex(text.replace(":", "").replace("-", ""))
    if len(raw) != 6:
        raise argparse.ArgumentTypeError(f"not a MAC address: {text}")
    return raw


def magic(mac):
    return b"\xff" * 6 + mac * 16


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--mac", type=parse_mac, action="append", required=True, help="PC to wake (repeatable)")
    ap.add_argument("--broadcast", default="255.255.255.255", help="LAN broadcast address")
    ap.add_argument("--listen", default="0.0.0.0")
    ap.add_argument("--port", type=int, default=40009)
    args = ap.parse_args()

    allowed = {magic(m): m.hex(":") for m in args.mac}
    last = {}
    rx = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    rx.bind((args.listen, args.port))
    tx = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    tx.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    print(f"relaying {', '.join(allowed.values())} from udp {args.listen}:{args.port} to {args.broadcast}", flush=True)
    while True:
        data, addr = rx.recvfrom(256)
        mac = allowed.get(data)
        now = time.monotonic()
        if mac is None or now - last.get(mac, -9) < 1:  # not ours, or a repeat within a second
            continue
        last[mac] = now
        try:
            for port in (9, 7):
                tx.sendto(data, (args.broadcast, port))
            print(f"woke {mac} for {addr[0]}", flush=True)
        except OSError as e:
            print(f"could not send: {e}", flush=True)


if __name__ == "__main__":
    main()

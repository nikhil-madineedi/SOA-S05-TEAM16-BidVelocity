"""
Runs `mvn test` (via mvnw.cmd or cached Maven) across all 6 BidVelocity microservices.
Usage: python run_all_tests.py
"""

import glob
import os
import shutil
import subprocess
import sys

MODULES = [
    "EurekaServer",
    "APIGateway",
    "UserService",
    "AuctionService",
    "BiddingService",
    "PaymentService",
]


def resolve_maven(module_dir):
    mvn = shutil.which("mvn")
    if mvn:
        return mvn
    local_wrapper = os.path.abspath(os.path.join(module_dir, "mvnw.cmd"))
    if os.path.exists(local_wrapper):
        return local_wrapper
    fallback_wrapper = os.path.abspath(os.path.join("UserService", "mvnw.cmd"))
    if os.path.exists(fallback_wrapper):
        return fallback_wrapper
    cached = sorted(glob.glob(os.path.join(os.path.expanduser("~"), ".m2", "wrapper", "dists", "**", "mvn.cmd"), recursive=True))
    if cached:
        return cached[-1]
    raise RuntimeError("Neither mvn nor mvnw.cmd could be located.")


def main():
    failed = []
    for mod in MODULES:
        print(f"\n================ {mod} ================")
        cmd = resolve_maven(mod)
        res = subprocess.run([cmd, "test"], cwd=mod, shell=True)
        if res.returncode != 0:
            failed.append(mod)

    print("\n================ SUMMARY ================")
    if failed:
        print("FAILED modules:", ", ".join(failed))
        sys.exit(1)
    print("ALL 6 MODULES PASSED SUCCESSFULLY!")


if __name__ == "__main__":
    main()

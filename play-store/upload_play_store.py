# /// script
# requires-python = ">=3.11"
# dependencies = [
#   "google-api-python-client>=2.150.0",
#   "google-auth>=2.35.0",
# ]
# ///
"""Upload Dark Fader metadata, graphics, screenshots, and AAB bundles via Google Play Developer API."""

from __future__ import annotations

import argparse
import os
import sys
from pathlib import Path

from google.oauth2 import service_account
from googleapiclient.discovery import build
from googleapiclient.errors import HttpError
from googleapiclient.http import MediaFileUpload

SCOPES = ["https://www.googleapis.com/auth/androidpublisher"]
REPO_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_KEY = REPO_ROOT / ".secrets" / "play-publisher-key.json"
DEFAULT_METADATA_DIR = REPO_ROOT / "fastlane" / "metadata" / "android"
DEFAULT_PACKAGE = "com.cputoasters.darkfader"


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Upload store metadata, images, and AAB releases to Google Play."
    )
    parser.add_argument(
        "--key",
        default=os.environ.get("PLAY_SERVICE_ACCOUNT_JSON", str(DEFAULT_KEY)),
        help="Path to the GCP service account JSON key.",
    )
    parser.add_argument(
        "--package",
        default=DEFAULT_PACKAGE,
        help=f"Android applicationId (default: {DEFAULT_PACKAGE}).",
    )
    parser.add_argument(
        "--language",
        default="en-US",
        help="BCP-47 store listing language code (default: en-US).",
    )
    parser.add_argument(
        "--metadata-dir",
        default=str(DEFAULT_METADATA_DIR),
        help="Base fastlane metadata directory.",
    )
    parser.add_argument(
        "--upload-metadata",
        action="store_true",
        help="Upload title, short description, and full description.",
    )
    parser.add_argument(
        "--upload-images",
        action="store_true",
        help="Upload icon, feature graphic, phone screenshots, and 10-inch tablet screenshots.",
    )
    parser.add_argument(
        "--aab",
        default=None,
        help="Path to a signed .aab bundle to upload and assign to --track.",
    )
    parser.add_argument(
        "--track",
        default="internal",
        help="Play track for --aab upload (default: internal).",
    )
    parser.add_argument(
        "--release-status",
        default="draft",
        choices=["draft", "completed", "halted", "inProgress"],
        help="Release status when assigning --aab to --track (default: draft).",
    )
    parser.add_argument(
        "--changes-not-sent-for-review",
        action="store_true",
        help="Pass changesNotSentForReview=true to edits.commit (only for apps that disallow auto-review).",
    )
    return parser.parse_args()


def read_text(path: Path) -> str | None:
    if not path.is_file():
        return None
    return path.read_text(encoding="utf-8").strip()


def upload_listing_metadata(service, package: str, edit_id: str, lang: str, lang_dir: Path) -> None:
    title = read_text(lang_dir / "title.txt")
    short_description = read_text(lang_dir / "short_description.txt")
    full_description = read_text(lang_dir / "full_description.txt")
    if not any([title, short_description, full_description]):
        print(f"No metadata text files found in {lang_dir}; skipping metadata upload.")
        return

    body = {"language": lang}
    if title is not None:
        body["title"] = title
    if short_description is not None:
        body["shortDescription"] = short_description
    if full_description is not None:
        body["fullDescription"] = full_description

    service.edits().listings().update(
        packageName=package,
        editId=edit_id,
        language=lang,
        body=body,
    ).execute()
    print(f"[OK] Updated {lang} listing metadata (title={title!r}).")


def upload_images(service, package: str, edit_id: str, lang: str, lang_dir: Path) -> None:
    images_dir = lang_dir / "images"
    groups: list[tuple[str, list[Path]]] = [
        ("icon", [images_dir / "icon.png"] if (images_dir / "icon.png").is_file() else []),
        (
            "featureGraphic",
            [images_dir / "featureGraphic.png"]
            if (images_dir / "featureGraphic.png").is_file()
            else [],
        ),
        (
            "phoneScreenshots",
            sorted((images_dir / "phoneScreenshots").glob("*.png"))
            if (images_dir / "phoneScreenshots").is_dir()
            else [],
        ),
        (
            "tenInchScreenshots",
            sorted((images_dir / "tenInchScreenshots").glob("*.png"))
            if (images_dir / "tenInchScreenshots").is_dir()
            else [],
        ),
    ]

    for image_type, files in groups:
        if not files:
            print(f"[SKIP] No files found for {image_type}.")
            continue
        service.edits().images().deleteall(
            packageName=package,
            editId=edit_id,
            language=lang,
            imageType=image_type,
        ).execute()
        for path in files:
            media = MediaFileUpload(str(path), mimetype="image/png", resumable=False)
            resp = (
                service.edits()
                .images()
                .upload(
                    packageName=package,
                    editId=edit_id,
                    language=lang,
                    imageType=image_type,
                    media_body=media,
                )
                .execute()
            )
            image_id = resp.get("image", {}).get("id", "unknown")
            print(f"[OK] Uploaded {image_type}: {path.name} (id={image_id})")


def upload_aab(
    service,
    package: str,
    edit_id: str,
    aab_path: Path,
    track: str,
    release_status: str,
    lang: str,
    lang_dir: Path,
) -> None:
    if not aab_path.is_file():
        raise FileNotFoundError(f"AAB file not found: {aab_path}")

    media = MediaFileUpload(str(aab_path), mimetype="application/octet-stream", resumable=True)
    bundle = (
        service.edits()
        .bundles()
        .upload(packageName=package, editId=edit_id, media_body=media)
        .execute()
    )
    version_code = bundle["versionCode"]
    print(f"[OK] Uploaded AAB {aab_path.name} (versionCode={version_code})")

    release: dict = {
        "name": str(version_code),
        "versionCodes": [str(version_code)],
        "status": release_status,
    }
    changelog = read_text(lang_dir / "changelogs" / f"{version_code}.txt")
    if changelog:
        release["releaseNotes"] = [{"language": lang, "text": changelog}]

    service.edits().tracks().update(
        packageName=package,
        editId=edit_id,
        track=track,
        body={"track": track, "releases": [release]},
    ).execute()
    print(f"[OK] Assigned versionCode {version_code} to track '{track}' ({release_status}).")


def handle_http_error(err: HttpError, package: str) -> None:
    status = getattr(err.resp, "status", None)
    detail = err.content.decode("utf-8", errors="replace") if err.content else str(err)
    print(f"[ERROR] Google Play API HTTP {status}: {detail}", file=sys.stderr)
    lower = detail.lower()
    if status == 404 or "applicationnotfound" in lower or "package not found" in lower:
        print(
            "\nGoogle Play requires the VERY FIRST signed .aab bundle to be uploaded once\n"
            f"manually in Play Console before the API can access '{package}'.\n"
            "Upload: app/build/outputs/bundle/release/app-release.aab\n"
            "Then re-run this script.",
            file=sys.stderr,
        )
    elif status == 403 or "permissiondenied" in lower:
        print(
            "\nPermission denied. Play Console IAM changes can take a few minutes to propagate.\n"
            "Verify the service account is invited under Users and permissions with access to\n"
            "Dark Fader (store presence + releases), then wait and retry.",
            file=sys.stderr,
        )


def main() -> int:
    args = parse_args()
    if not (args.upload_metadata or args.upload_images or args.aab):
        print(
            "Nothing to do. Pass one or more of --upload-metadata, --upload-images, or --aab.",
            file=sys.stderr,
        )
        return 2

    key_path = Path(args.key)
    if not key_path.is_file():
        print(f"Service account key not found: {key_path}", file=sys.stderr)
        return 1

    lang_dir = Path(args.metadata_dir) / args.language
    credentials = service_account.Credentials.from_service_account_file(
        str(key_path), scopes=SCOPES
    )
    service = build("androidpublisher", "v3", credentials=credentials, cache_discovery=False)

    edit_id: str | None = None
    committed = False
    try:
        edit = service.edits().insert(body={}, packageName=args.package).execute()
        edit_id = edit["id"]
        print(f"[OK] Opened edit {edit_id} for {args.package}")

        if args.upload_metadata:
            upload_listing_metadata(service, args.package, edit_id, args.language, lang_dir)
        if args.upload_images:
            upload_images(service, args.package, edit_id, args.language, lang_dir)
        if args.aab:
            upload_aab(
                service,
                args.package,
                edit_id,
                Path(args.aab),
                args.track,
                args.release_status,
                args.language,
                lang_dir,
            )

        commit_kwargs: dict = {
            "packageName": args.package,
            "editId": edit_id,
        }
        if args.changes_not_sent_for_review:
            commit_kwargs["changesNotSentForReview"] = True
        try:
            service.edits().commit(**commit_kwargs).execute()
        except HttpError as commit_err:
            detail = (
                commit_err.content.decode("utf-8", errors="replace")
                if commit_err.content
                else str(commit_err)
            )
            if (
                not args.changes_not_sent_for_review
                and "changesnotsentforreview" in detail.lower()
            ):
                print(
                    "[INFO] Retrying commit with changesNotSentForReview=true..."
                )
                commit_kwargs["changesNotSentForReview"] = True
                service.edits().commit(**commit_kwargs).execute()
            else:
                raise
        committed = True
        print(
            f"[OK] Committed edit {edit_id} "
            f"(changesNotSentForReview={commit_kwargs.get('changesNotSentForReview', 'unset')})."
        )
        return 0
    except HttpError as err:
        handle_http_error(err, args.package)
        return 1
    finally:
        if edit_id is not None and not committed:
            try:
                service.edits().delete(packageName=args.package, editId=edit_id).execute()
                print(f"[OK] Deleted uncommitted edit {edit_id}.")
            except Exception as cleanup_err:
                print(
                    f"[WARN] Could not delete uncommitted edit {edit_id}: {cleanup_err}",
                    file=sys.stderr,
                )


if __name__ == "__main__":
    raise SystemExit(main())

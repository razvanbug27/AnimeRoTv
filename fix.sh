#!/usr/bin/env bash
# Add the API-use permission required by Firebase CLI, then request a new deployment.
set -euo pipefail
project=anime-ro-tv
repo=razvanbug27/AnimeRoTv
gcloud projects add-iam-policy-binding "$project" --member="serviceAccount:github-deploy@$project.iam.gserviceaccount.com" --role=roles/serviceusage.serviceUsageConsumer --condition=None --quiet >/dev/null
echo "Permission configured."
gh workflow run firebase-hosting.yml --ref main --repo "$repo"
echo "Firebase deployment test requested. Check GitHub Actions for the result."

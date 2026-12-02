#!/usr/bin/env bash
# One-time configuration for Firebase Hosting from this repository's main branch.
# Uses short-lived OIDC credentials; never creates or prints a private key.
set -euo pipefail
cd "$(dirname "$0")"
project=anime-ro-tv
number=113460753539
repo=razvanbug27/AnimeRoTv
sa="github-deploy@$project.iam.gserviceaccount.com"
pool=animerotv-github
provider=github
actual="$(gcloud projects describe "$project" --format='value(projectNumber)')"
[[ "$actual" == "$number" ]] || { echo "Unexpected Google Cloud project; stopping."; exit 1; }
[[ "$(gh api "repos/$repo" --jq .id)" == 1469018616 ]] || { echo "Unexpected GitHub repository; stopping."; exit 1; }
echo "Setting up temporary deployment credentials for $repo only."
gcloud services enable iam.googleapis.com iamcredentials.googleapis.com sts.googleapis.com --project="$project"
for role in roles/firebasehosting.admin roles/serviceusage.apiKeysViewer; do
  gcloud projects add-iam-policy-binding "$project" --member="serviceAccount:$sa" --role="$role" --condition=None --quiet >/dev/null
done
if ! gcloud iam workload-identity-pools describe "$pool" --location=global --project="$project" >/dev/null 2>&1; then
  gcloud iam workload-identity-pools create "$pool" --location=global --project="$project" --display-name="AnimeRoTv GitHub deployments"
fi
mapping='google.subject=assertion.sub,attribute.repository_id=assertion.repository_id'
condition="assertion.repository_id == '1469018616' && assertion.repository_owner_id == '360314685' && assertion.ref == 'refs/heads/main' && assertion.workflow_ref == 'razvanbug27/AnimeRoTv/.github/workflows/firebase-hosting.yml@refs/heads/main' && (assertion.event_name == 'push' || assertion.event_name == 'workflow_dispatch')"
if ! gcloud iam workload-identity-pools providers describe "$provider" --workload-identity-pool="$pool" --location=global --project="$project" >/dev/null 2>&1; then
  gcloud iam workload-identity-pools providers create-oidc "$provider" --workload-identity-pool="$pool" --location=global --project="$project" --issuer-uri=https://token.actions.githubusercontent.com --attribute-mapping="$mapping" --attribute-condition="$condition" --display-name="AnimeRoTv main"
else
  gcloud iam workload-identity-pools providers update-oidc "$provider" --workload-identity-pool="$pool" --location=global --project="$project" --attribute-mapping="$mapping" --attribute-condition="$condition"
fi
gcloud iam service-accounts add-iam-policy-binding "$sa" --project="$project" --role=roles/iam.workloadIdentityUser --member="principalSet://iam.googleapis.com/projects/$number/locations/global/workloadIdentityPools/$pool/attribute.repository_id/1469018616" --quiet >/dev/null
gh variable set FIREBASE_WIF_READY --repo "$repo" --body true
echo "SETUP COMPLETE. Test the Firebase Hosting workflow from GitHub Actions."

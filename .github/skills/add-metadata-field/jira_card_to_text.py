#!/usr/bin/env python3
"""Print a Jira card's summary and rich-text fields as plain text.

Usage: jira_card_to_text.py <ISSUE-KEY | Jira URL>
Requires `acli` to be authenticated against national-archives.atlassian.net.
"""
import json
import re
import subprocess
import sys


def issue_key(arg):
    match = re.search(r"selectedIssue=([A-Z][A-Z0-9]+-\d+)", arg) or re.search(r"([A-Z][A-Z0-9]+-\d+)", arg)
    if not match:
        sys.exit(f"Could not find a Jira issue key in: {arg}")
    return match.group(1)


def adf_to_text(node, depth=0, out=None):
    out = [] if out is None else out
    node_type = node.get("type")
    if node_type == "text":
        out.append(node["text"])
        return out
    if node_type == "hardBreak":
        out.append("\n")
        return out
    if node_type == "mention":
        out.append(node.get("attrs", {}).get("text", ""))
        return out
    if node_type == "listItem":
        out.append("\n" + "  " * depth + "- ")
    elif node_type in ("paragraph", "heading") and not (out and out[-1].endswith("- ")):
        out.append("\n" + "  " * depth)
    elif node_type == "tableRow":
        out.append("\n| ")
    child_depth = depth + 1 if node_type in ("bulletList", "orderedList") else depth
    for child in node.get("content", []):
        adf_to_text(child, child_depth, out)
    if node_type in ("tableCell", "tableHeader"):
        out.append(" | ")
    return out


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    key = issue_key(sys.argv[1])
    result = subprocess.run(
        ["acli", "jira", "workitem", "view", key, "--fields", "*all", "--json"],
        capture_output=True, text=True,
    )
    if result.returncode != 0:
        sys.exit(f"acli failed for {key}:\n{result.stderr or result.stdout}")
    fields = json.loads(result.stdout)["fields"]
    print(f"KEY: {key}")
    print(f"SUMMARY: {fields.get('summary')}")
    print(f"TYPE: {fields['issuetype']['name']}  STATUS: {fields['status']['name']}")
    docs = {k: v for k, v in fields.items() if isinstance(v, dict) and v.get("type") == "doc"}
    if "description" in docs:
        docs = {"description": docs.pop("description"), **docs}
    for name, doc in docs.items():
        print(f"\n===== {name} =====")
        print("".join(adf_to_text(doc)).strip())
    comments = (fields.get("comment") or {}).get("comments", [])
    for comment in comments:
        print(f"\n===== comment by {comment['author']['displayName']} ({comment['created']}) =====")
        print("".join(adf_to_text(comment["body"])).strip())


if __name__ == "__main__":
    main()

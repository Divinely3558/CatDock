#!/bin/bash
# CatDock 版本号维护脚本（PEP440）：只写对应的 VERSION 文件，不碰 git / README / 构建
#
# 两条轨独立演进：
#   网页（日期轨）   web/VERSION      YY.MM.DD[{a|b|rc}N][.postN]
#   Android（语义轨）Android/VERSION  X.Y.Z[{a|b|rc}N][.postN]
#
# 用法:
#   sh/bump_version.sh web [--pre a|b|rc] [--post] [--dry-run]
#   sh/bump_version.sh android {major|minor|patch} [--pre a|b|rc] [--dry-run]
#   sh/bump_version.sh android --post [--dry-run]      # 当前基线追加 / 递增 post
#   sh/bump_version.sh --check                         # 校验两条轨的版本号格式
#
# 规则:
#   - 日期段 / 序号段不补零（PEP440 会剥离前导零，统一用规范形式）
#   - 无后缀 = 正式版；同日阶段顺序为 a → b → rc → 正式 → post
#   - 新版本必须严格大于当前值，否则报错并提示合法做法

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
WEB_FILE="${PROJECT_DIR}/web/VERSION"
ANDROID_FILE="${PROJECT_DIR}/Android/VERSION"

RED=$'\033[0;31m'
GREEN=$'\033[0;32m'
YELLOW=$'\033[1;33m'
NC=$'\033[0m'

info() { echo -e "${GREEN}[INFO]${NC} $1"; }
warn() { echo -e "${YELLOW}[WARN]${NC} $1"; }
die()  { echo -e "${RED}[ERROR]${NC} $1" >&2; exit 1; }

usage() {
  cat <<'EOF'
CatDock 版本号维护（PEP440）

  sh/bump_version.sh web [--pre a|b|rc] [--post] [--dry-run]
  sh/bump_version.sh android {major|minor|patch} [--pre a|b|rc] [--dry-run]
  sh/bump_version.sh android --post [--dry-run]
  sh/bump_version.sh --check

说明:
  网页格式   YY.MM.DD[{a|b|rc}N][.postN]   日期取当天，同日多版按阶段 + 序号递增
  Android   X.Y.Z[{a|b|rc}N][.postN]       显式指定 major / minor / patch
  --pre     预发布后缀（a / b / rc），序号从 0 起自动递增
  --post    当日正式版之后的小修补（.post0 / .post1 …）
  --dry-run 只打印将要写入的值，不落盘
  --check   只校验两个 VERSION 文件是否合法
EOF
}

# 去掉前导零；空值按 0 处理
norm() {
  local v="$1"
  if [ -z "$v" ]; then
    echo 0
  else
    echo $((10#$v))
  fi
}

# 阶段权重：a=1 b=2 rc=3 正式=4 post=5（PEP440 顺序）
tier_of() { # $1=预发布类型(空/a/b/rc) $2=post 序号(空为无)
  local post="${2:-}"
  case "${1:-}" in
    a) echo 1 ;;
    b) echo 2 ;;
    rc) echo 3 ;;
    *) if [ -n "$post" ]; then echo 5; else echo 4; fi ;;
  esac
}

# versionCode：(X*10000 + Y*100 + Z) * 1000 + 阶段*100 + 序号
version_code() { # $1=X $2=Y $3=Z $4=预发布类型 $5=预发布序号 $6=post 序号
  local pre="${4:-}" pre_num="${5:-}" post_num="${6:-}"
  local tier num=0
  tier="$(tier_of "$pre" "$post_num")"
  [ -n "$pre_num" ] && num=$((10#$pre_num))
  [ -n "$post_num" ] && num=$((10#$post_num))
  echo $(( ($1 * 10000 + $2 * 100 + $3) * 1000 + tier * 100 + num ))
}

web_parse() { # $1=版本串；成功则设置 W_YY W_MM W_DD W_PRE W_PRE_N W_POST_N
  W_YY=""; W_MM=""; W_DD=""; W_PRE=""; W_PRE_N=""; W_POST_N=""
  [[ "$1" =~ ^([0-9]{2})\.([0-9]{1,2})\.([0-9]{1,2})((a|b|rc)([0-9]+))?(\.post([0-9]+))?$ ]] || return 1
  W_YY="${BASH_REMATCH[1]}"
  W_MM="${BASH_REMATCH[2]}"
  W_DD="${BASH_REMATCH[3]}"
  W_PRE="${BASH_REMATCH[5]}"
  W_PRE_N="${BASH_REMATCH[6]}"
  W_POST_N="${BASH_REMATCH[8]}"
  return 0
}

android_parse() { # $1=版本串；成功则设置 A_MAJOR A_MINOR A_PATCH A_PRE A_PRE_N A_POST_N
  A_MAJOR=""; A_MINOR=""; A_PATCH=""; A_PRE=""; A_PRE_N=""; A_POST_N=""
  [[ "$1" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)((a|b|rc)([0-9]+))?(\.post([0-9]+))?$ ]] || return 1
  A_MAJOR="${BASH_REMATCH[1]}"
  A_MINOR="${BASH_REMATCH[2]}"
  A_PATCH="${BASH_REMATCH[3]}"
  A_PRE="${BASH_REMATCH[5]}"
  A_PRE_N="${BASH_REMATCH[6]}"
  A_POST_N="${BASH_REMATCH[8]}"
  return 0
}

# 网页序号：日期 * 100000 + 阶段 * 10000 + 序号
web_ordinal() { # $1=YY $2=MM $3=DD $4=预发布类型 $5=预发布序号 $6=post 序号
  local pre="${4:-}" pre_num="${5:-}" post_num="${6:-}"
  local day tier num=0
  day=$(( $(norm "$1") * 10000 + $(norm "$2") * 100 + $(norm "$3") ))
  tier="$(tier_of "$pre" "$post_num")"
  [ -n "$pre_num" ] && num=$((10#$pre_num))
  [ -n "$post_num" ] && num=$((10#$post_num))
  echo $(( day * 100000 + tier * 10000 + num ))
}

fmt_web() { # $1=YY $2=MM $3=DD $4=预发布类型 $5=预发布序号 $6=post 序号
  local pre="${4:-}" pre_num="${5:-}" post_num="${6:-}" s
  s="$(norm "$1").$(norm "$2").$(norm "$3")"
  [ -n "$pre" ] && s="${s}${pre}$(norm "$pre_num")"
  [ -n "$post_num" ] && s="${s}.post$(norm "$post_num")"
  echo "$s"
}

fmt_android() { # 参数同 fmt_web，但无前导零归一化
  local pre="${4:-}" pre_num="${5:-}" post_num="${6:-}" s="$1.$2.$3"
  [ -n "$pre" ] && s="${s}${pre}${pre_num}"
  [ -n "$post_num" ] && s="${s}.post${post_num}"
  echo "$s"
}

read_web() {
  [ -f "$WEB_FILE" ] || die "找不到 web/VERSION"
  tr -d '[:space:]' < "$WEB_FILE"
}

read_android() {
  [ -f "$ANDROID_FILE" ] || die "找不到 Android/VERSION"
  tr -d '[:space:]' < "$ANDROID_FILE"
}

bump_web() {
  local pre_kind="$1" want_post="$2" dry_run="$3"
  local current new=""
  current="$(read_web)"
  [ -n "$current" ] || die "web/VERSION 为空"

  web_parse "$current" || die "web/VERSION 当前值不合法（需符合 YY.MM.DD[{a|b|rc}N][.postN]）：\"$current\""
  local cur_ordinal
  cur_ordinal=$(web_ordinal "$W_YY" "$W_MM" "$W_DD" "$W_PRE" "$W_PRE_N" "$W_POST_N")

  local cur_yy cur_mm cur_dd same_day=0
  cur_yy="$(norm "$W_YY")"; cur_mm="$(norm "$W_MM")"; cur_dd="$(norm "$W_DD")"
  local ty tm td
  ty="$(norm "$(date +%y)")"
  tm="$(norm "$(date +%m)")"
  td="$(norm "$(date +%d)")"
  [ "$cur_yy" = "$ty" ] && [ "$cur_mm" = "$tm" ] && [ "$cur_dd" = "$td" ] && same_day=1

  if [ -n "$pre_kind" ]; then
    if [ "$same_day" = "1" ] && [ -n "$W_PRE" ]; then
      if [ "$W_PRE" = "$pre_kind" ]; then
        new="$(fmt_web "$ty" "$tm" "$td" "$pre_kind" "$(( $(norm "$W_PRE_N") + 1 ))")"
      else
        local cur_tier new_tier
        cur_tier="$(tier_of "$W_PRE" "")"
        new_tier="$(tier_of "$pre_kind" "")"
        [ "$new_tier" -gt "$cur_tier" ] \
          || die "当日已存在更高阶段预发布 ${current}，不能回退到 ${pre_kind}"
        new="$(fmt_web "$ty" "$tm" "$td" "$pre_kind" 0)"
      fi
    elif [ "$same_day" = "1" ]; then
      die "当日已发布正式版 / 修补版 ${current}，不能再发预发布；请次日再发，或用 --post 追加修补"
    else
      new="$(fmt_web "$ty" "$tm" "$td" "$pre_kind" 0)"
    fi
  elif [ "$want_post" = "1" ]; then
    if [ "$same_day" = "1" ] && [ -n "$W_POST_N" ]; then
      new="$(fmt_web "$ty" "$tm" "$td" "" "" "$(( $(norm "$W_POST_N") + 1 ))")"
    elif [ "$same_day" = "1" ] && [ -z "$W_PRE" ]; then
      new="$(fmt_web "$ty" "$tm" "$td" "" "" 0)"
    elif [ "$same_day" = "1" ]; then
      die "当日尚为预发布 ${current}，请先发正式版（不带 --pre / --post）再加 --post"
    else
      new="$(fmt_web "$ty" "$tm" "$td" "" "" 0)"
    fi
  else
    if [ "$same_day" = "1" ] && [ -n "$W_PRE" ]; then
      new="$(fmt_web "$ty" "$tm" "$td" "" "" "")"
    elif [ "$same_day" = "1" ] && [ -z "$W_POST_N" ]; then
      die "当日正式版 ${current} 已存在，请用 --post 追加修补，或次日再发"
    elif [ "$same_day" = "1" ]; then
      die "当日已有修补版 ${current}，请用 --post 递增，或次日再发"
    else
      new="$(fmt_web "$ty" "$tm" "$td" "" "" "")"
    fi
  fi

  web_parse "$new" || die "生成结果不合法：${new}"
  local new_ordinal
  new_ordinal=$(web_ordinal "$W_YY" "$W_MM" "$W_DD" "$W_PRE" "$W_PRE_N" "$W_POST_N")
  [ "$new_ordinal" -gt "$cur_ordinal" ] || die "新版本 ${new} 未大于当前 ${current}，已中止"

  info "网页版本：${current} → ${new}"
  if [ "$dry_run" = "1" ]; then
    warn "dry-run：未写入 ${WEB_FILE}"
    return
  fi
  printf '%s\n' "$new" > "$WEB_FILE"
  info "已写入 ${WEB_FILE}"
}

bump_android() {
  local level="$1" pre_kind="$2" want_post="$3" dry_run="$4"
  local current new=""
  current="$(read_android)"
  [ -n "$current" ] || die "Android/VERSION 为空"

  android_parse "$current" || die "Android/VERSION 当前值不合法（需符合 X.Y.Z[{a|b|rc}N][.postN]）：\"$current\""
  local mj mn pt cur_mj cur_mn cur_pt cur_pre cur_pre_n cur_post_n
  cur_mj="$(norm "$A_MAJOR")"; cur_mn="$(norm "$A_MINOR")"; cur_pt="$(norm "$A_PATCH")"
  cur_pre="$A_PRE"; cur_pre_n="$A_PRE_N"; cur_post_n="$A_POST_N"
  mj="$cur_mj"; mn="$cur_mn"; pt="$cur_pt"

  if [ -z "$level" ] && [ "$want_post" = "1" ]; then
    # 不带升级级别时，直接在当前基线上追加 post
    local post_n=0
    [ -n "$A_POST_N" ] && post_n=$(( $(norm "$A_POST_N") + 1 ))
    [ -n "$A_PRE" ] && die "当前仍为预发布 ${current}，请先发布正式版再加 --post"
    new="$(fmt_android "$mj" "$mn" "$pt" "" "" "$post_n")"
  else
    case "$level" in
      major) mj=$((mj + 1)); mn=0; pt=0 ;;
      minor) mn=$((mn + 1)); pt=0 ;;
      patch) pt=$((pt + 1)) ;;
      *) die "缺少升级级别（major / minor / patch），或改用 android --post" ;;
    esac
    if [ -n "$pre_kind" ]; then
      new="$(fmt_android "$mj" "$mn" "$pt" "$pre_kind" 0 "")"
    elif [ "$want_post" = "1" ]; then
      new="$(fmt_android "$mj" "$mn" "$pt" "" "" 0)"
    else
      new="$(fmt_android "$mj" "$mn" "$pt" "" "" "")"
    fi
  fi

  android_parse "$new" || die "生成结果不合法：${new}"
  if [ "$mj" -gt 209 ] || [ "$mn" -gt 99 ] || [ "$pt" -gt 99 ] \
     || { [ -n "$A_PRE_N" ] && [ "$A_PRE_N" -gt 99 ]; } \
     || { [ -n "$A_POST_N" ] && [ "$A_POST_N" -gt 99 ]; }; then
    die "生成结果超出约束（X ≤ 209，Y / Z / N ≤ 99）：${new}"
  fi

  local cur_code new_code
  cur_code="$(version_code "$cur_mj" "$cur_mn" "$cur_pt" "$cur_pre" "$cur_pre_n" "$cur_post_n")"
  new_code="$(version_code "$mj" "$mn" "$pt" "$A_PRE" "$A_PRE_N" "$A_POST_N")"
  [ "$new_code" -gt "$cur_code" ] \
    || die "新版本 ${new} 的 versionCode ${new_code} 未大于当前 ${current} 的 ${cur_code}，已中止"

  info "Android 版本：${current} → ${new}（versionCode ${new_code}）"
  if [ "$dry_run" = "1" ]; then
    warn "dry-run：未写入 ${ANDROID_FILE}"
    return
  fi
  printf '%s\n' "$new" > "$ANDROID_FILE"
  info "已写入 ${ANDROID_FILE}"
}

check_versions() {
  local failed=0
  local web android
  web="$(tr -d '[:space:]' < "$WEB_FILE" 2>/dev/null || true)"
  android="$(tr -d '[:space:]' < "$ANDROID_FILE" 2>/dev/null || true)"

  if web_parse "$web"; then
    info "web/VERSION     ${web}    （日期轨 YY.MM.DD[{a|b|rc}N][.postN]）"
  else
    echo -e "${RED}[ERROR]${NC} web/VERSION 不合法：\"${web}\"" >&2
    failed=1
  fi

  if android_parse "$android"; then
    local code
    code="$(version_code "$(norm "$A_MAJOR")" "$(norm "$A_MINOR")" "$(norm "$A_PATCH")" "$A_PRE" "$A_PRE_N" "$A_POST_N")"
    info "Android/VERSION ${android}    （语义轨 X.Y.Z[{a|b|rc}N][.postN]，versionCode ${code}）"
  else
    echo -e "${RED}[ERROR]${NC} Android/VERSION 不合法：\"${android}\"" >&2
    failed=1
  fi

  [ "$failed" -eq 0 ] || exit 1
  info "版本号格式校验通过"
}

main() {
  local target="" level="" pre_kind="" want_post=0 dry_run=0
  while [ $# -gt 0 ]; do
    case "$1" in
      web|android) target="$1" ;;
      major|minor|patch) level="$1" ;;
      --pre)
        shift
        pre_kind="${1:-}"
        case "$pre_kind" in
          a|b|rc) ;;
          *) die "--pre 只接受 a / b / rc" ;;
        esac
        ;;
      --post) want_post=1 ;;
      --dry-run) dry_run=1 ;;
      --check) target="check" ;;
      -h|--help) usage; exit 0 ;;
      *) die "未知参数：$1（用 --help 查看用法）" ;;
    esac
    shift
  done

  [ -n "$target" ] || { usage; exit 1; }
  [ -n "$pre_kind" ] && [ "$want_post" = "1" ] && die "--pre 与 --post 不能同时使用"

  case "$target" in
    web) bump_web "$pre_kind" "$want_post" "$dry_run" ;;
    android) bump_android "$level" "$pre_kind" "$want_post" "$dry_run" ;;
    check) check_versions ;;
  esac
}

main "$@"

#!/system/bin/sh
# ==============================================================================
# Ultra Game Mode+ v10.3 Cyber Ultimate — Auto-Triggered Hardware & GPU Engine
# Author: Rakibul Islam Rifat / Black Rose | OriginOS 4/5/6/7 | Snapdragon & Dimensity
#
# AUTO-LIFECYCLE:
#  - Auto-starts strictly when an Ultra Game Mode app starts (is_game_mode=1)
#  - Restores 100% stock hardware state, clears temporary GPU props, and EXITS outside games
#
# SIDEBAR-SYNCED MODES:
#  - Battery Saver -> ~58% CPU / ~55% GPU cap, stock thermals
#  - Balanced      -> 100% stock dynamic clocks & thermals (untouched if never boosted; fully restored after MONSTER+)
#  - MONSTER+      -> Full unthrottled performance (Thermal Control disabled -> zero CPU/GPU drops)
# ==============================================================================

export PATH="$PATH:/system/bin:/vendor/bin:/data/adb/ksu/bin:/data/adb/magisk:/data/adb/ap/bin"

CFG_FILE="/data/local/tmp/ugm_config.env"
STATUS_FILE="/data/local/tmp/ugm_telemetry.txt"
PIDFILE="/data/local/tmp/ugm_engine.pid"
STOCK_DIR="/data/local/tmp/ugm_stock_caps"
HW_CACHE="/data/local/tmp/ugm_hw_cache.env"
HW_CACHE_VER="904"

CPU_BASE="/sys/devices/system/cpu/cpufreq"
MSM_PERF="/sys/kernel/msm_performance/parameters/cpu_max_freq"
KGSL="/sys/class/kgsl/kgsl-3d0"
THERMAL_DIR="/sys/class/thermal"
BATT_TEMP="/sys/class/power_supply/battery/temp"
FAS_DIR="/sys/rsc/fas"
CPUCAP_NOTIF="/sys/rsc/cpucap_notif"

DE_GPU_CFG="/data/user_de/0/com.vivo.gamecube/files/ultra_gpu_cfg"
CE_GPU_CFG="/data/data/com.vivo.gamecube/files/ultra_gpu_cfg"
DE_SEL="/data/user_de/0/com.vivo.gamecube/files/ultra_selected_games.txt"
CE_SEL="/data/data/com.vivo.gamecube/files/ultra_selected_games.txt"
GC_DB="/data/data/com.vivo.gamecube/databases/game_cube.db"
DE_PROF_DIR="/data/user_de/0/com.vivo.gamecube/profiles"
CE_PROF_DIR="/data/data/com.vivo.gamecube/profiles"

# Never die on SIGHUP when launched detached from su/setsid
trap '' HUP

if [ "$1" != "--sync-only" ] && [ "$1" != "--sync-whitelists" ]; then
    if [ -f "$PIDFILE" ]; then
        OLD_PID=""
        read -r OLD_PID < "$PIDFILE" 2>/dev/null
        if [ -n "$OLD_PID" ] && [ "$OLD_PID" != "$$" ]; then
            kill -TERM "$OLD_PID" 2>/dev/null
            sleep 0.2 2>/dev/null || sleep 1
        fi
    fi
    printf "%s\n" "$$" > "$PIDFILE"
    chmod 0644 "$PIDFILE" 2>/dev/null
fi
mkdir -p "$STOCK_DIR"

HAS_RESETPROP=0
command -v resetprop >/dev/null 2>&1 && HAS_RESETPROP=1

set_prop() {
    if [ "$HAS_RESETPROP" = "1" ]; then
        if [ -n "$2" ]; then
            resetprop -n "$1" "$2" 2>/dev/null
        else
            resetprop -d "$1" 2>/dev/null || resetprop --delete "$1" 2>/dev/null
        fi
    else
        [ -n "$2" ] && setprop "$1" "$2" 2>/dev/null
    fi
}

w_raw() {
    [ -e "$1" ] && printf "%s" "$2" > "$1" 2>/dev/null
}

w_node() {
    [ -e "$1" ] || return 0
    chmod 0664 "$1" 2>/dev/null
    printf "%s" "$2" > "$1" 2>/dev/null
}

w_lock() {
    [ -e "$1" ] || return 0
    chmod 0664 "$1" 2>/dev/null
    printf "%s" "$2" > "$1" 2>/dev/null
    chmod 0444 "$1" 2>/dev/null
}

calc_pct() {
    echo $(( ($1 / 100) * $2 ))
}

pick_freq_le() {
    target="$1"
    freqs="$2"
    best=""
    lowest=""
    for f in $freqs; do
        case "$f" in ''|*[!0-9]*) continue ;; esac
        if [ -z "$lowest" ] || [ "$f" -lt "$lowest" ]; then lowest="$f"; fi
        if [ "$f" -le "$target" ]; then
            if [ -z "$best" ] || [ "$f" -gt "$best" ]; then best="$f"; fi
        fi
    done
    if [ -n "$best" ]; then echo "$best"; else echo "$lowest"; fi
}

# Defaults (overridden live by /data/local/tmp/ugm_config.env)
CFG_PERF_PROFILE="overdrive"
CFG_COMPAT_BYPASS=0
CFG_CPU_GOV_PERF=1
CFG_GPU_MAX_LOCK=1
CFG_DDR_BUS_MAX=1
CFG_UFS_TURBO=1
CFG_GAME_PRIO_BOOST=1
CFG_THERMAL_BYPASS=1
CFG_THERMAL_CUTOFF_C=90
CFG_BATT_CUTOFF_C10=460
CFG_RAM_CLEAN_LAUNCH=0
CFG_GPU_OVERRIDE=1
CFG_GPU_PRESET="balanced"
CFG_GPU_MSAA="off"
CFG_GPU_ANISO="off"
CFG_GPU_TEXQ="Default"
CFG_GPU_LOD="0.0"
CFG_GPU_AUTOVRS=1
CFG_GPU_DISABLE_VSYNC=0
CFG_GPU_SKIP_PVAL=1
CFG_GPU_DOWNSCALE="off"
CFG_MONSTER_3MODE=1
CFG_KPL_SKIN=1
CFG_BYPASS_CHARGE=1
CFG_MEMC_ENABLE=1
CFG_SR_ENABLE=1
CFG_VAA_ENABLE=1
CFG_NATIVE_RT_ONLY=0

load_config() {
    [ -f "$CFG_FILE" ] && . "$CFG_FILE" 2>/dev/null
}

# ==============================================================================
# 1. Fast Universal Multi-SoC Hardware Discovery (Pure Builtins + Boot Cache)
# ==============================================================================
BOOT_ID=""
read -r BOOT_ID < /proc/sys/kernel/random/boot_id 2>/dev/null
CACHE_OK=0
if [ -f "$HW_CACHE" ]; then
    CACHED_VER=""
    CACHED_BOOT=""
    . "$HW_CACHE" 2>/dev/null
    if [ "$CACHED_VER" = "$HW_CACHE_VER" ] && [ -n "$BOOT_ID" ] && [ "$CACHED_BOOT" = "$BOOT_ID" ] && [ -n "$POLICIES" ]; then
        CACHE_OK=1
    fi
fi

if [ "$CACHE_OK" != "1" ]; then
    SOC_MODEL=$(getprop ro.vivo.product.platform 2>/dev/null)
    [ -z "$SOC_MODEL" ] && SOC_MODEL=$(getprop ro.soc.model 2>/dev/null)
    [ -z "$SOC_MODEL" ] && SOC_MODEL=$(getprop ro.board.platform 2>/dev/null)
    [ -z "$SOC_MODEL" ] && SOC_MODEL=$(getprop ro.hardware 2>/dev/null)
    DEVICE_MODEL=$(getprop ro.product.model 2>/dev/null)
    OS_VER=$(getprop ro.vivo.os.build.display.id 2>/dev/null)
    [ -z "$OS_VER" ] && OS_VER=$(getprop ro.vivo.rom.version 2>/dev/null)

    DISP_IC=$(getprop persist.vivo.displayic.ver 2>/dev/null)
    [ -z "$DISP_IC" ] && DISP_IC=$(getprop ro.vivo.displayic.ver 2>/dev/null)
    HAS_QCHIP=0
    if [ -n "$DISP_IC" ] || [ -e /dev/iris ] || [ -e /dev/pxlw_iris ]; then
        HAS_QCHIP=1
    fi
    HAS_BYPASS_HW=0
    if [ -e /sys/class/cms_class/game_bypass_charge_flag ] || [ -e /sys/class/power_supply/battery/input_suspend ] || [ -e /sys/class/power_supply/battery/charging_enabled ]; then
        HAS_BYPASS_HW=1
    fi

    # Discover CPU clusters & prebuild batched chmod lists
    POLICIES=""
    CPU_LOCK_NODES=""
    for p in "$CPU_BASE"/policy*; do
        [ -d "$p" ] || continue
        pname="${p##*/}"
        POLICIES="$POLICIES $pname"
        CPU_LOCK_NODES="$CPU_LOCK_NODES $p/scaling_governor $p/scaling_min_freq $p/scaling_max_freq"
        cmin=""; cmax=""; cgov=""; avail_govs=""; avail=""
        read -r cmin < "$p/cpuinfo_min_freq" 2>/dev/null
        read -r cmax < "$p/cpuinfo_max_freq" 2>/dev/null
        read -r cgov < "$p/scaling_governor" 2>/dev/null
        read -r avail_govs < "$p/scaling_available_governors" 2>/dev/null
        read -r avail < "$p/scaling_available_frequencies" 2>/dev/null
        if [ -z "$cgov" ] || [ "$cgov" = "performance" ]; then
            case " $avail_govs " in
                *" walt "*) cgov="walt" ;;
                *" schedutil "*) cgov="schedutil" ;;
                *" interactive "*) cgov="interactive" ;;
                *) cgov="walt" ;;
            esac
        fi

        pscap=""
        mfloor="$cmin"
        if [ -n "$cmax" ] && [ -n "$avail" ]; then
            pscap=$(pick_freq_le "$(calc_pct "$cmax" 58)" "$avail")
            mfloor=$(pick_freq_le "$(calc_pct "$cmax" 52)" "$avail")
        fi
        [ -z "$pscap" ] && pscap="$cmax"
        [ -z "$mfloor" ] && mfloor="$cmin"

        printf "%s" "$cmin" > "$STOCK_DIR/${pname}.min"
        printf "%s" "$cmax" > "$STOCK_DIR/${pname}.max"
        printf "%s" "$cgov" > "$STOCK_DIR/${pname}.gov"
        printf "%s" "$pscap" > "$STOCK_DIR/${pname}.pscap"
        printf "%s" "$mfloor" > "$STOCK_DIR/${pname}.mfloor"
    done

    # Discover GPU (Qualcomm Adreno KGSL or MediaTek Mali / GED / gpufreqv2)
    GPU_VENDOR="Unknown"
    GPU_DEVFREQ=""
    GPU_AVAIL=""
    GPU_MAX=""
    GPU_MIN=""
    GPU_PS_CAP=""
    GPU_M_FLOOR=""
    GPU_LOWEST_LVL=8
    GPU_STOCK_DEF=8
    GPU_PS_CAP_LVL=0
    GPU_M_FLOOR_LVL=8
    GPU_STOCK_GOV=""
    GPU_STOCK_THROTTLE="1"

    if [ -d "$KGSL" ]; then
        GPU_VENDOR="Adreno"
        GPU_DEVFREQ="$KGSL/devfreq"
        read -r GPU_AVAIL < "$KGSL/gpu_available_frequencies" 2>/dev/null
        nlvl=""
        read -r nlvl < "$KGSL/num_pwrlevels" 2>/dev/null
        if [ -n "$nlvl" ] && [ "$nlvl" -gt 1 ] 2>/dev/null; then GPU_LOWEST_LVL=$(( nlvl - 1 )); fi
        read -r GPU_STOCK_DEF < "$KGSL/default_pwrlevel" 2>/dev/null
        [ -z "$GPU_STOCK_DEF" ] && GPU_STOCK_DEF="$GPU_LOWEST_LVL"
        [ -f "$KGSL/throttling" ] && read -r GPU_STOCK_THROTTLE < "$KGSL/throttling" 2>/dev/null
        [ -z "$GPU_STOCK_THROTTLE" ] && GPU_STOCK_THROTTLE="1"
        [ -f "$GPU_DEVFREQ/governor" ] && read -r GPU_STOCK_GOV < "$GPU_DEVFREQ/governor" 2>/dev/null
        [ "$GPU_STOCK_GOV" = "performance" ] && GPU_STOCK_GOV="msm-adreno-tz"
    else
        for d in /sys/class/devfreq/*mali* /sys/class/devfreq/*gpu* /sys/class/devfreq/*gpufreq*; do
            if [ -d "$d" ] && [ -f "$d/available_frequencies" ]; then
                GPU_VENDOR="MediaTek"
                GPU_DEVFREQ="$d"
                read -r GPU_AVAIL < "$d/available_frequencies" 2>/dev/null
                [ -f "$d/governor" ] && read -r GPU_STOCK_GOV < "$d/governor" 2>/dev/null
                [ "$GPU_STOCK_GOV" = "performance" ] && GPU_STOCK_GOV="simple_ondemand"
                break
            fi
        done
        if [ "$GPU_VENDOR" = "Unknown" ]; then
            if [ -d /proc/gpufreqv2 ] || [ -d /proc/gpufreq ] || [ -d /sys/module/ged ]; then
                GPU_VENDOR="MediaTek"
            fi
        fi
    fi

    for f in $GPU_AVAIL; do
        case "$f" in ''|*[!0-9]*) continue ;; esac
        if [ -z "$GPU_MAX" ] || [ "$f" -gt "$GPU_MAX" ]; then GPU_MAX="$f"; fi
        if [ -z "$GPU_MIN" ] || [ "$f" -lt "$GPU_MIN" ]; then GPU_MIN="$f"; fi
    done
    if [ -n "$GPU_MAX" ] && [ -n "$GPU_AVAIL" ]; then
        GPU_PS_CAP=$(pick_freq_le "$(calc_pct "$GPU_MAX" 55)" "$GPU_AVAIL")
        GPU_M_FLOOR=$(pick_freq_le "$(calc_pct "$GPU_MAX" 50)" "$GPU_AVAIL")
    fi
    [ -z "$GPU_PS_CAP" ] && GPU_PS_CAP="$GPU_MIN"
    [ -z "$GPU_M_FLOOR" ] && GPU_M_FLOOR="$GPU_MIN"

    # In KGSL: level 0 = highest freq (GPU_MAX), GPU_LOWEST_LVL = lowest freq (GPU_MIN)
    if [ "$GPU_VENDOR" = "Adreno" ]; then
        GPU_PS_CAP_LVL=0
        GPU_M_FLOOR_LVL=0
        for f in $GPU_AVAIL; do
            case "$f" in ''|*[!0-9]*) continue ;; esac
            [ "$f" -gt "$GPU_PS_CAP" ] && GPU_PS_CAP_LVL=$(( GPU_PS_CAP_LVL + 1 ))
            [ "$f" -gt "$GPU_M_FLOOR" ] && GPU_M_FLOOR_LVL=$(( GPU_M_FLOOR_LVL + 1 ))
        done
        [ "$GPU_PS_CAP_LVL" -gt "$GPU_LOWEST_LVL" ] && GPU_PS_CAP_LVL="$GPU_LOWEST_LVL"
        [ "$GPU_M_FLOOR_LVL" -gt "$GPU_LOWEST_LVL" ] && GPU_M_FLOOR_LVL="$GPU_LOWEST_LVL"
    fi

    # Discover DDR / LLCC / L3 / Bus BW nodes (Snapdragon bus_dcvs + devfreq + MediaTek)
    BUS_NODES=""
    BUS_RW_FILES=""
    typeset -l bname_l 2>/dev/null || true
    for d in /sys/devices/system/cpu/bus_dcvs/DDR/* /sys/devices/system/cpu/bus_dcvs/L3/* /sys/devices/system/cpu/bus_dcvs/LLCC/* /sys/devices/system/cpu/bus_dcvs/DDRQOS/* /sys/class/devfreq/*; do
        [ -d "$d" ] || continue
        [ -f "$d/min_freq" ] && [ -f "$d/max_freq" ] || continue
        bname_l="${d##*/}"
        case "$d" in
            /sys/devices/system/cpu/bus_dcvs/*)
                ;;
            *)
                case "$bname_l" in
                    *kgsl-3d0*|*mali*|*gpufreq*) continue ;;
                    *ddr*|*llcc*|*l3*|*bw*|*memlat*|*gpubw*|*bus*|*dram*|*busmon*) ;;
                    *) continue ;;
                esac
                ;;
        esac
        bmin=""; bmax=""
        read -r bmin < "$d/min_freq" 2>/dev/null
        read -r bmax < "$d/max_freq" 2>/dev/null
        if [ -n "$bmax" ] && [ "$bmax" -gt 0 ] 2>/dev/null; then
            safe_b="${d//[!A-Za-z0-9_]/_}"
            printf "%s" "$bmin" > "$STOCK_DIR/bus_${safe_b}.min"
            printf "%s" "$bmax" > "$STOCK_DIR/bus_${safe_b}.max"
            BUS_NODES="$BUS_NODES $d"
            BUS_RW_FILES="$BUS_RW_FILES $d/min_freq $d/max_freq"
        fi
    done

    # Discover UFS clock scaling nodes
    UFS_CLK_NODES=""
    for u in /sys/devices/platform/soc/*.ufshc/clkscale_enable /sys/devices/platform/*.ufshc/clkscale_enable /sys/class/scsi_host/host*/../../../clkscale_enable; do
        [ -f "$u" ] && UFS_CLK_NODES="$UFS_CLK_NODES $u"
    done

    # Discover ALL cooling devices affecting CPU, GPU, DDR, UFS, or Display FPS
    SOFT_COOLERS=""
    GPU_COOLERS=""
    typeset -l ctype_l 2>/dev/null || true
    for cd in "$THERMAL_DIR"/cooling_device*; do
        [ -d "$cd" ] && [ -f "$cd/cur_state" ] || continue
        ctype_l=""
        read -r ctype_l < "$cd/type" 2>/dev/null
        case "$ctype_l" in
            *batt*|*chg*|*charge*|*pmic*|*usb*|*modem*|*pa*|*lcd*|*panel*|*backlight*|*camera*) continue ;;
            *gpu*|*kgsl*|*mali*|*gpufreq*)
                SOFT_COOLERS="$SOFT_COOLERS $cd/cur_state"
                GPU_COOLERS="$GPU_COOLERS $cd/cur_state"
                ;;
            *display-fps*|*thermal-cpufreq*|*thermal-devfreq*|*cpufreq*|*cpu-cluster*|*thermal-cluster*|*pause-cpu*|*thermal-pause*|*cpu-hotplug*|*cpu*|*ddr*|*cdsp*|*mtk-cl*|*ppm*|*ufs*)
                SOFT_COOLERS="$SOFT_COOLERS $cd/cur_state"
                ;;
        esac
    done

    # Discover ALL thermal zones controlling CPU/GPU/FPS/DDR/skin (by name AND by cdev binding!)
    SOFT_ZONES=""
    CPU_TEMP_ZONES=""
    typeset -l ztype_l 2>/dev/null || true
    typeset -l cdev_l 2>/dev/null || true
    for tz in "$THERMAL_DIR"/thermal_zone*; do
        [ -d "$tz" ] || continue
        ztype_l=""
        read -r ztype_l < "$tz/type" 2>/dev/null
        case "$ztype_l" in *cpu*|*tsens*|*soc*|*mtktscpu*) CPU_TEMP_ZONES="$CPU_TEMP_ZONES $tz/temp" ;; esac
        [ -f "$tz/mode" ] || continue
        case "$ztype_l" in
            *batt*|*chg*|*charge*|*vbat*|*ibat*|*usb*|*flash*|*modem*|*mdmss*|*pa*|*wls*|*qgauge*) continue ;;
        esac
        matched=0
        case "$ztype_l" in
            *skin*|*shell*|*board*|*quiet*|*xo*|*cpu*|*gpu*|*gpuss*|*ddr*|*nsp*|*video*|*sys-therm*|*tshell*|*ap_ntc*|*mtkts*|*socd*|*soc*)
                matched=1 ;;
        esac
        if [ "$matched" = "0" ] && [ -e "$tz/cdev0" ]; then
            for c in "$tz"/cdev*; do
                [ -r "$c/type" ] || continue
                cdev_l=""
                read -r cdev_l < "$c/type" 2>/dev/null
                case "$cdev_l" in
                    *kgsl*|*gpu*|*mali*|*gpufreq*|*cpufreq*|*cpu-cluster*|*thermal-pause*|*cpu-hotplug*|*display-fps*|*ddr-cdev*)
                        matched=1
                        break ;;
                esac
            done
        fi
        [ "$matched" = "1" ] && SOFT_ZONES="$SOFT_ZONES $tz/mode"
    done

    # Discover ALL thermal & frequency-limiting services present on this ROM (QCOM & MediaTek)
    THERMAL_SVCS=""
    for svc in \
        thermal-engine vendor.thermal-engine vendor.thermal-hal vendor.thermal-hal-2-0 \
        vendor.qti-thermal qti_thermal thermal_manager thermal thermald thermalloadalgod thermal_core mtk_thermal \
        poweropt-service; do
        st=$(getprop "init.svc.$svc" 2>/dev/null)
        [ -n "$st" ] && THERMAL_SVCS="$THERMAL_SVCS $svc"
    done

    STOCK_FLA=""; STOCK_FAS=""; STOCK_FAS_MEM=""
    read -r STOCK_FLA < "$FAS_DIR/fla_enable" 2>/dev/null
    [ -z "$STOCK_FLA" ] && STOCK_FLA="1"
    read -r STOCK_FAS < "$FAS_DIR/enable" 2>/dev/null
    [ -z "$STOCK_FAS" ] && STOCK_FAS="0"
    read -r STOCK_FAS_MEM < "$FAS_DIR/fas_mem/enable" 2>/dev/null
    [ -z "$STOCK_FAS_MEM" ] && STOCK_FAS_MEM="1"
    STOCK_FAS_GC=""
    read -r STOCK_FAS_GC < "$FAS_DIR/fas_gc_freq_limit" 2>/dev/null
    [ -z "$STOCK_FAS_GC" ] && STOCK_FAS_GC="1"
    STOCK_SWAPPINESS=""
    read -r STOCK_SWAPPINESS < /proc/sys/vm/swappiness 2>/dev/null
    [ -z "$STOCK_SWAPPINESS" ] && STOCK_SWAPPINESS="100"

    # Persist hardware cache for this boot (<15ms reload on next game launch!)
    {
        printf "CACHED_VER='%s'\n" "$HW_CACHE_VER"
        printf "CACHED_BOOT='%s'\n" "$BOOT_ID"
        printf "SOC_MODEL='%s'\n" "$SOC_MODEL"
        printf "DEVICE_MODEL='%s'\n" "$DEVICE_MODEL"
        printf "OS_VER='%s'\n" "$OS_VER"
        printf "HAS_QCHIP='%s'\n" "$HAS_QCHIP"
        printf "HAS_BYPASS_HW='%s'\n" "$HAS_BYPASS_HW"
        printf "POLICIES='%s'\n" "$POLICIES"
        printf "CPU_LOCK_NODES='%s'\n" "$CPU_LOCK_NODES"
        printf "GPU_VENDOR='%s'\n" "$GPU_VENDOR"
        printf "GPU_DEVFREQ='%s'\n" "$GPU_DEVFREQ"
        printf "GPU_MAX='%s'\n" "$GPU_MAX"
        printf "GPU_MIN='%s'\n" "$GPU_MIN"
        printf "GPU_PS_CAP='%s'\n" "$GPU_PS_CAP"
        printf "GPU_M_FLOOR='%s'\n" "$GPU_M_FLOOR"
        printf "GPU_LOWEST_LVL='%s'\n" "$GPU_LOWEST_LVL"
        printf "GPU_STOCK_DEF='%s'\n" "$GPU_STOCK_DEF"
        printf "GPU_PS_CAP_LVL='%s'\n" "$GPU_PS_CAP_LVL"
        printf "GPU_M_FLOOR_LVL='%s'\n" "$GPU_M_FLOOR_LVL"
        printf "GPU_STOCK_GOV='%s'\n" "$GPU_STOCK_GOV"
        printf "GPU_STOCK_THROTTLE='%s'\n" "$GPU_STOCK_THROTTLE"
        printf "BUS_NODES='%s'\n" "$BUS_NODES"
        printf "BUS_RW_FILES='%s'\n" "$BUS_RW_FILES"
        printf "UFS_CLK_NODES='%s'\n" "$UFS_CLK_NODES"
        printf "SOFT_COOLERS='%s'\n" "$SOFT_COOLERS"
        printf "GPU_COOLERS='%s'\n" "$GPU_COOLERS"
        printf "SOFT_ZONES='%s'\n" "$SOFT_ZONES"
        printf "CPU_TEMP_ZONES='%s'\n" "$CPU_TEMP_ZONES"
        printf "THERMAL_SVCS='%s'\n" "$THERMAL_SVCS"
        printf "STOCK_FLA='%s'\n" "$STOCK_FLA"
        printf "STOCK_FAS='%s'\n" "$STOCK_FAS"
        printf "STOCK_FAS_MEM='%s'\n" "$STOCK_FAS_MEM"
        printf "STOCK_FAS_GC='%s'\n" "$STOCK_FAS_GC"
        printf "STOCK_SWAPPINESS='%s'\n" "$STOCK_SWAPPINESS"
    } > "${HW_CACHE}.tmp" 2>/dev/null
    mv -f "${HW_CACHE}.tmp" "$HW_CACHE" 2>/dev/null
    chmod 0644 "$HW_CACHE" 2>/dev/null
fi

apply_capability_props() {
    [ "$CFG_MONSTER_3MODE" = "1" ] && {
        set_prop ro.vivo.support_monster_plus true
        set_prop ro.vivo.support_monster_plus_combine true
    }
    set_prop persist.vivo.gamecube.support_fps 1
    [ "$CFG_KPL_SKIN" = "1" ] && set_prop persist.vivo.gamecube.kpl.support 1
    if [ "$CFG_BYPASS_CHARGE" = "1" ] && { [ "$HAS_BYPASS_HW" = "1" ] || [ "$CFG_COMPAT_BYPASS" = "1" ]; }; then
        set_prop persist.vivo.game_bypass_charge_support 1
        set_prop persist.vivo.all_bypass_charge_support 1
    fi
    set_prop persist.sys.supportvivosync 1
    if [ "$CFG_MEMC_ENABLE" = "1" ] && { [ "$HAS_QCHIP" = "1" ] || [ "$CFG_COMPAT_BYPASS" = "1" ]; }; then
        set_prop sys.game.memc.sw.enable 1
    fi
    if [ "$CFG_SR_ENABLE" = "1" ] && { [ "$HAS_QCHIP" = "1" ] || [ "$CFG_COMPAT_BYPASS" = "1" ]; }; then
        set_prop sys.game.vsr.pp.enable 1
    fi
    if [ "$CFG_VAA_ENABLE" = "1" ] && { [ "$HAS_QCHIP" = "1" ] || [ "$GPU_VENDOR" = "Adreno" ] || [ "$CFG_COMPAT_BYPASS" = "1" ]; }; then
        set_prop sys.game.vaa.gles.enable 1
        set_prop sys.game.vaa.vivo.enable 1
        set_prop sys.game.vaa.vulkan.enable 1
    fi
    if [ "$CFG_NATIVE_RT_ONLY" = "1" ]; then
        set_prop sys.game.xpq.gles.enable 1
        set_prop sys.game.xpq.vivo.enable 1
        set_prop sys.game.xpq.vulkan.enable 1
    else
        set_prop sys.game.xpq.gles.enable ""
        set_prop sys.game.xpq.vivo.enable ""
        set_prop sys.game.xpq.vulkan.enable ""
    fi
    set_prop sys.game.camera.enable 1
    set_prop persist.sys.support.g2m 1
    set_prop persist.debug.rms.thermal_fps_adjuster false
    set_prop persist.vivo.audio.feature.game_custom_sound_effect.enable true
    set_prop persist.vivo.audio.feature.game_custom_sound_effect_enhancement.enable true
    set_prop persist.vivo.audio.feature.game_custom_sound_effect_spatializer.enable true

    settings put global game_memc_vsr_mutex_apps "" 2>/dev/null
    settings put global xpq_conflict_list_apps "" 2>/dev/null
    settings put secure autovrs_support 1 2>/dev/null
}

read_selected_games() {
    if [ -s "$DE_SEL" ]; then
        awk 'NF && !seen[$0]++' "$DE_SEL" 2>/dev/null
    elif [ -s "$CE_SEL" ]; then
        awk 'NF && !seen[$0]++' "$CE_SEL" 2>/dev/null
    elif [ -f "$GC_DB" ] && command -v sqlite3 >/dev/null 2>&1; then
        sqlite3 -cmd ".timeout 1500" "$GC_DB" "SELECT DISTINCT TRIM(package_name) FROM supportGamesTable WHERE package_name IS NOT NULL AND TRIM(package_name) != '';" 2>/dev/null
    fi
}

sync_selected_whitelists_and_profiles() {
    settings put global game_memc_vsr_mutex_apps "" 2>/dev/null
    settings put global xpq_conflict_list_apps "" 2>/dev/null
    if [ "$CFG_NATIVE_RT_ONLY" != "1" ]; then
        settings put global xpq_whitelist_apps "" 2>/dev/null
        settings put global xpq_value_from_gamecube 0 2>/dev/null
    fi

    SEL_PKGS=$(read_selected_games | tr '\r' ' ')
    SEL_COUNT=0
    for _p in $SEL_PKGS; do SEL_COUNT=$(( SEL_COUNT + 1 )); done
    SYNCED_COUNT="$SEL_COUNT"
    [ -z "$SEL_PKGS" ] && return 0

    for WL_KEY in vaa_whitelist_apps vsr_whitelist_apps xpq_whitelist_apps; do
        [ "$WL_KEY" = "vaa_whitelist_apps" ] && [ "$CFG_VAA_ENABLE" != "1" ] && continue
        [ "$WL_KEY" = "vsr_whitelist_apps" ] && [ "$CFG_SR_ENABLE" != "1" ] && continue
        [ "$WL_KEY" = "xpq_whitelist_apps" ] && [ "$CFG_NATIVE_RT_ONLY" != "1" ] && continue
        CUR=$(settings get global "$WL_KEY" 2>/dev/null | tr -d '\r\n')
        [ "$CUR" = "null" ] && CUR=""
        NEW="$CUR"
        for PKG in $SEL_PKGS; do
            case ";$NEW;" in
                *";$PKG;"*) ;;
                *) if [ -n "$NEW" ]; then NEW="${NEW};${PKG}"; else NEW="$PKG"; fi ;;
            esac
        done
        [ "$NEW" != "$CUR" ] && [ -n "$NEW" ] && settings put global "$WL_KEY" "$NEW" 2>/dev/null
    done

    # Sync Adreno binary <pkg>-gpu protobuf profiles into /data/vendor/gaming (real QSPM HAL path)
    # Strictly on Qualcomm Adreno devices only!
    if [ "$GPU_VENDOR" = "Adreno" ] && [ "$CFG_GPU_OVERRIDE" = "1" ] && [ -d /data/vendor/gaming ]; then
        for PKG in $SEL_PKGS; do
            SRC_PROF=""
            if [ -f "$DE_PROF_DIR/${PKG}-gpu" ]; then
                SRC_PROF="$DE_PROF_DIR/${PKG}-gpu"
            elif [ -f "$CE_PROF_DIR/${PKG}-gpu" ]; then
                SRC_PROF="$CE_PROF_DIR/${PKG}-gpu"
            fi
            if [ -n "$SRC_PROF" ]; then
                cp -f "$SRC_PROF" "/data/vendor/gaming/${PKG}-gpu.tmp" 2>/dev/null && mv -f "/data/vendor/gaming/${PKG}-gpu.tmp" "/data/vendor/gaming/${PKG}-gpu" 2>/dev/null
                chown system:system "/data/vendor/gaming/${PKG}-gpu" 2>/dev/null
                chmod 0664 "/data/vendor/gaming/${PKG}-gpu" 2>/dev/null
                chcon u:object_r:vendor_qspmhal_data_file:s0 "/data/vendor/gaming/${PKG}-gpu" 2>/dev/null || restorecon "/data/vendor/gaming/${PKG}-gpu" 2>/dev/null
            fi
        done
    fi
}

# ==============================================================================
# 2. Ultra-Fast Batched Hardware Control Primitives (<200ms Transitions!)
# ==============================================================================
is_screen_on() {
    found_bl=0
    for bl in /sys/class/backlight/*/brightness; do
        [ -f "$bl" ] || continue
        found_bl=1
        val=""
        read -r val < "$bl" 2>/dev/null
        [ -n "$val" ] && [ "$val" -gt 0 ] 2>/dev/null && return 0
    done
    [ "$found_bl" = "1" ] && return 1
    return 0
}

get_batt_temp_c10() {
    t=""
    read -r t < "$BATT_TEMP" 2>/dev/null
    case "$t" in ''|*[!0-9-]*) echo 350 ;; *) echo "$t" ;; esac
}

get_max_cpu_temp_c() {
    max_c=42
    for tf in $CPU_TEMP_ZONES; do
        t=""
        read -r t < "$tf" 2>/dev/null
        case "$t" in ''|*[!0-9]*) continue ;; esac
        if [ "$t" -gt 1000 ]; then c=$(( t / 1000 )); else c="$t"; fi
        [ "$c" -lt 130 ] && [ "$c" -gt "$max_c" ] && max_c="$c"
    done
    echo "$max_c"
}

# Completely disables ALL thermal & frequency-limiting controls in MONSTER+ (batched chmod: ~150ms!)
disable_all_thermal_control() {
    [ "$CFG_THERMAL_BYPASS" != "1" ] && return 0
    for svc in $THERMAL_SVCS; do stop "$svc" 2>/dev/null; done

    # Single batched chmod unlock -> pure builtin writes -> single batched chmod 0444 lock
    chmod 0664 $SOFT_ZONES $SOFT_COOLERS \
        "$FAS_DIR/enable" "$FAS_DIR/fla_enable" "$FAS_DIR/fas_mem/enable" "$FAS_DIR/fas_gc_freq_limit" "$CPUCAP_NOTIF" 2>/dev/null

    for zm in $SOFT_ZONES; do printf "disabled" > "$zm" 2>/dev/null; done
    for cs in $SOFT_COOLERS; do printf "0" > "$cs" 2>/dev/null; done
    w_raw "$FAS_DIR/enable" "0"
    w_raw "$FAS_DIR/fla_enable" "0"
    w_raw "$FAS_DIR/fas_mem/enable" "0"
    w_raw "$FAS_DIR/fas_gc_freq_limit" "0"
    w_raw "$CPUCAP_NOTIF" "0"

    chmod 0444 $SOFT_ZONES $SOFT_COOLERS \
        "$FAS_DIR/enable" "$FAS_DIR/fla_enable" "$FAS_DIR/fas_mem/enable" "$FAS_DIR/fas_gc_freq_limit" "$CPUCAP_NOTIF" 2>/dev/null

    settings put system vivo_gamethermal_switch 0 2>/dev/null
    # MediaTek PPM / FPSGO / FBT uncap if present
    w_raw /proc/ppm/enabled "0"
    w_raw /sys/module/fpsgo/parameters/enable "1"
    w_raw /sys/module/mtk_fpsgo/parameters/enable "1"
    w_raw /sys/kernel/fpsgo/fbt/boost_ta "1"
}

restore_all_thermal_control() {
    chmod 0664 $SOFT_COOLERS $SOFT_ZONES \
        "$FAS_DIR/enable" "$FAS_DIR/fla_enable" "$FAS_DIR/fas_mem/enable" "$FAS_DIR/fas_gc_freq_limit" "$CPUCAP_NOTIF" 2>/dev/null

    for cs in $SOFT_COOLERS; do printf "0" > "$cs" 2>/dev/null; done
    for zm in $SOFT_ZONES; do printf "enabled" > "$zm" 2>/dev/null; done
    w_raw "$FAS_DIR/enable" "$STOCK_FAS"
    w_raw "$FAS_DIR/fla_enable" "$STOCK_FLA"
    w_raw "$FAS_DIR/fas_mem/enable" "$STOCK_FAS_MEM"
    w_raw "$FAS_DIR/fas_gc_freq_limit" "${STOCK_FAS_GC:-1}"
    w_raw "$CPUCAP_NOTIF" "1"
    w_raw /proc/ppm/enabled "1"

    for svc in $THERMAL_SVCS; do start "$svc" 2>/dev/null; done
    settings put system vivo_gamethermal_switch 1 2>/dev/null
}

uncap_msm_perf() {
    [ -e "$MSM_PERF" ] && w_lock "$MSM_PERF" "0:2147483647 1:2147483647 2:2147483647 3:2147483647 4:2147483647 5:2147483647 6:2147483647 7:2147483647"
}

set_bus_ddr_mode() {
    [ -z "$BUS_NODES" ] && return 0
    mode="$1"
    chmod 0664 $BUS_RW_FILES 2>/dev/null
    for d in $BUS_NODES; do
        safe_b="${d//[!A-Za-z0-9_]/_}"
        bmin=""; bmax=""
        read -r bmin < "$STOCK_DIR/bus_${safe_b}.min" 2>/dev/null
        read -r bmax < "$STOCK_DIR/bus_${safe_b}.max" 2>/dev/null
        if [ "$mode" = "max" ] && [ "$CFG_DDR_BUS_MAX" = "1" ]; then
            [ -n "$bmax" ] && printf "%s" "$bmax" > "$d/max_freq" 2>/dev/null
            [ -n "$bmax" ] && printf "%s" "$bmax" > "$d/min_freq" 2>/dev/null
        else
            [ -n "$bmin" ] && printf "%s" "$bmin" > "$d/min_freq" 2>/dev/null
            [ -n "$bmax" ] && printf "%s" "$bmax" > "$d/max_freq" 2>/dev/null
        fi
    done
    if [ "$mode" = "max" ] && [ "$CFG_DDR_BUS_MAX" = "1" ]; then
        chmod 0444 $BUS_RW_FILES 2>/dev/null
    fi
}

set_ufs_mode() {
    mode="$1"
    if [ "$mode" = "turbo" ] && [ "$CFG_UFS_TURBO" = "1" ]; then
        for u in $UFS_CLK_NODES; do w_raw "$u" "0"; done
        for q in /sys/block/sda/queue /sys/block/sdb/queue /sys/block/sdc/queue; do
            [ -d "$q" ] || continue
            w_raw "$q/iostats" "0"
            w_raw "$q/read_ahead_kb" "512"
            w_raw "$q/nr_requests" "256"
        done
    else
        for u in $UFS_CLK_NODES; do w_raw "$u" "1"; done
        for q in /sys/block/sda/queue /sys/block/sdb/queue /sys/block/sdc/queue; do
            [ -d "$q" ] || continue
            w_raw "$q/iostats" "1"
            w_raw "$q/read_ahead_kb" "128"
            w_raw "$q/nr_requests" "128"
        done
    fi
}

set_uclamp_mode() {
    mode="$1"
    for cg in /dev/cpuctl/top-app /sys/fs/cgroup/top-app; do
        [ -d "$cg" ] || continue
        if [ "$mode" = "overdrive" ]; then
            w_raw "$cg/cpu.uclamp.min" "100"
            w_raw "$cg/cpu.uclamp.max" "max"
            w_raw "$cg/cpu.uclamp.latency_sensitive" "1"
        elif [ "$mode" = "monster" ]; then
            w_raw "$cg/cpu.uclamp.min" "45"
            w_raw "$cg/cpu.uclamp.max" "max"
            w_raw "$cg/cpu.uclamp.latency_sensitive" "1"
        else
            w_raw "$cg/cpu.uclamp.min" "0"
            w_raw "$cg/cpu.uclamp.max" "max"
            w_raw "$cg/cpu.uclamp.latency_sensitive" "0"
        fi
    done
    if [ "$mode" = "overdrive" ]; then
        w_raw /proc/sys/kernel/sched_boost "1"
        w_raw /proc/sys/vm/swappiness "10"
        w_raw /proc/sys/vm/vfs_cache_pressure "50"
    else
        w_raw /proc/sys/kernel/sched_boost "0"
        w_raw /proc/sys/vm/swappiness "${STOCK_SWAPPINESS:-100}"
        w_raw /proc/sys/vm/vfs_cache_pressure "100"
    fi
}

LAST_BOOSTED_PID=""
boost_foreground_game_pid() {
    [ "$CFG_GAME_PRIO_BOOST" != "1" ] && return 0
    fg_pkg="$1"
    [ -z "$fg_pkg" ] && return 0
    gpid=$(pidof "$fg_pkg" 2>/dev/null)
    gpid="${gpid%% *}"
    [ -z "$gpid" ] && return 0
    [ "$gpid" = "$LAST_BOOSTED_PID" ] && return 0
    LAST_BOOSTED_PID="$gpid"
    renice -n -20 -p "$gpid" 2>/dev/null
    command -v ionice >/dev/null 2>&1 && ionice -c 1 -n 0 -p "$gpid" 2>/dev/null
    [ -f /dev/cpuset/top-app/tasks ] && printf "%s" "$gpid" > /dev/cpuset/top-app/tasks 2>/dev/null
    [ -f /dev/cpuctl/top-app/cgroup.procs ] && printf "%s" "$gpid" > /dev/cpuctl/top-app/cgroup.procs 2>/dev/null
}

unboost_game_pid() {
    if [ -n "$LAST_BOOSTED_PID" ]; then
        renice -n 0 -p "$LAST_BOOSTED_PID" 2>/dev/null
        command -v ionice >/dev/null 2>&1 && ionice -c 2 -n 4 -p "$LAST_BOOSTED_PID" 2>/dev/null
        LAST_BOOSTED_PID=""
    fi
}

KGSL_LOCK_NODES="$KGSL/thermal_pwrlevel $KGSL/throttling $KGSL/min_pwrlevel $KGSL/max_pwrlevel $KGSL/default_pwrlevel $KGSL/max_gpuclk $KGSL/force_no_nap $KGSL/devfreq/governor $KGSL/devfreq/min_freq $KGSL/devfreq/max_freq"

# Persistent dirty marker + live sysfs residue detector so Balanced/Battery NEVER stay stuck after restart!
DIRTY_FILE="/data/local/tmp/ugm_hw_dirty"
DIRTY_HW=0

mark_hw_dirty() {
    DIRTY_HW=1
    printf "1" > "$DIRTY_FILE" 2>/dev/null
}

clear_hw_dirty() {
    DIRTY_HW=0
    rm -f "$DIRTY_FILE" 2>/dev/null
}

has_boost_residue() {
    [ -f "$DIRTY_FILE" ] && return 0
    for pname in $POLICIES; do
        p="$CPU_BASE/$pname"
        [ -d "$p" ] || continue
        cur_gov=""; cur_min=""; cmax=""
        read -r cur_gov < "$p/scaling_governor" 2>/dev/null
        read -r cur_min < "$p/scaling_min_freq" 2>/dev/null
        read -r cmax < "$STOCK_DIR/${pname}.max" 2>/dev/null
        [ "$cur_gov" = "performance" ] && return 0
        [ ! -w "$p/scaling_max_freq" ] && return 0
        [ ! -w "$p/scaling_min_freq" ] && return 0
        [ ! -w "$p/scaling_governor" ] && return 0
        [ -n "$cmax" ] && [ "$cur_min" = "$cmax" ] && return 0
    done
    if [ "$GPU_VENDOR" = "Adreno" ] && [ -d "$KGSL" ]; then
        fclk=""; fnap=""; ggov=""
        read -r fclk < "$KGSL/force_clk_on" 2>/dev/null
        read -r fnap < "$KGSL/force_no_nap" 2>/dev/null
        read -r ggov < "$KGSL/devfreq/governor" 2>/dev/null
        [ "$fclk" = "1" ] && return 0
        [ "$fnap" = "1" ] && return 0
        [ "$ggov" = "performance" ] && return 0
        [ ! -w "$KGSL/max_pwrlevel" ] && return 0
    fi
    return 1
}

restore_stock_everything() {
    if [ "$1" != "force" ] && [ "$DIRTY_HW" = "0" ] && [ "$THERMAL_STATE" = "stock" ] && ! has_boost_residue; then
        return 0
    fi

    # 1. Batch-unlock CPU, GPU & Bus nodes and restore exact stock dynamic scaling BEFORE restarting thermal HALs
    chmod 0664 "$MSM_PERF" $CPU_LOCK_NODES $KGSL_LOCK_NODES $BUS_RW_FILES 2>/dev/null
    [ -e "$MSM_PERF" ] && w_raw "$MSM_PERF" "0:2147483647 1:2147483647 2:2147483647 3:2147483647 4:2147483647 5:2147483647 6:2147483647 7:2147483647"

    for pname in $POLICIES; do
        p="$CPU_BASE/$pname"
        [ -d "$p" ] || continue
        cmin=""; cmax=""; cgov=""
        read -r cmin < "$STOCK_DIR/${pname}.min" 2>/dev/null
        read -r cmax < "$STOCK_DIR/${pname}.max" 2>/dev/null
        read -r cgov < "$STOCK_DIR/${pname}.gov" 2>/dev/null
        [ -n "$cgov" ] && w_raw "$p/scaling_governor" "$cgov"
        [ -n "$cmax" ] && w_raw "$p/scaling_max_freq" "$cmax"
        [ -n "$cmin" ] && w_raw "$p/scaling_min_freq" "$cmin"
        [ -n "$cmax" ] && w_raw "$p/scaling_max_freq" "$cmax"
    done

    if [ "$GPU_VENDOR" = "Adreno" ] && [ -d "$KGSL" ]; then
        w_raw "$KGSL/force_clk_on" "0"
        w_raw "$KGSL/force_bus_on" "0"
        w_raw "$KGSL/force_rail_on" "0"
        w_raw "$KGSL/force_no_nap" "0"
        w_raw "$KGSL/bus_split" "1"
        w_raw "$KGSL/throttling" "$GPU_STOCK_THROTTLE"
        # KGSL: always widen min_pwrlevel FIRST so max_pwrlevel <= min_pwrlevel is valid
        w_raw "$KGSL/min_pwrlevel" "$GPU_LOWEST_LVL"
        w_raw "$KGSL/max_pwrlevel" "0"
        w_raw "$KGSL/default_pwrlevel" "$GPU_STOCK_DEF"
        w_raw "$KGSL/thermal_pwrlevel" "0"
        w_raw "$KGSL/devfreq/adrenoboost" "0"
        [ -n "$GPU_STOCK_GOV" ] && w_raw "$KGSL/devfreq/governor" "$GPU_STOCK_GOV"
        [ -n "$GPU_MAX" ] && w_raw "$KGSL/max_gpuclk" "$GPU_MAX"
        [ -n "$GPU_MIN" ] && w_raw "$KGSL/devfreq/min_freq" "$GPU_MIN"
        [ -n "$GPU_MAX" ] && w_raw "$KGSL/devfreq/max_freq" "$GPU_MAX"
    elif [ "$GPU_VENDOR" = "MediaTek" ]; then
        w_raw /proc/gpufreqv2/fix_target_opp_index "-1"
        w_raw /proc/gpufreq/gpufreq_opp_freq "0"
        w_raw /sys/module/ged/parameters/ged_boost_enable "0"
        w_raw /sys/module/ged/parameters/gpu_boost_enable "0"
        w_raw /sys/module/ged/parameters/gx_boost_on "0"
        if [ -n "$GPU_DEVFREQ" ] && [ -d "$GPU_DEVFREQ" ]; then
            chmod 0664 "$GPU_DEVFREQ/governor" "$GPU_DEVFREQ/min_freq" "$GPU_DEVFREQ/max_freq" 2>/dev/null
            [ -n "$GPU_STOCK_GOV" ] && w_raw "$GPU_DEVFREQ/governor" "$GPU_STOCK_GOV"
            [ -n "$GPU_MIN" ] && w_raw "$GPU_DEVFREQ/min_freq" "$GPU_MIN"
            [ -n "$GPU_MAX" ] && w_raw "$GPU_DEVFREQ/max_freq" "$GPU_MAX"
        fi
    fi

    set_bus_ddr_mode "stock"
    set_ufs_mode "stock"
    set_uclamp_mode "stock"
    unboost_game_pid

    # 2. Re-enable thermal zones, cooling devices, FAS/FLA, and thermal HAL services
    if [ "$THERMAL_STATE" != "stock" ] || [ "$1" = "force" ]; then
        restore_all_thermal_control
        THERMAL_STATE="stock"
    fi

    clear_hw_dirty
}

apply_battery_low() {
    restore_stock_everything force
    mark_hw_dirty
    chmod 0664 "$MSM_PERF" $CPU_LOCK_NODES $KGSL_LOCK_NODES 2>/dev/null
    for pname in $POLICIES; do
        p="$CPU_BASE/$pname"
        [ -d "$p" ] || continue
        cmin=""; cgov=""; pscap=""
        read -r cmin < "$STOCK_DIR/${pname}.min" 2>/dev/null
        read -r cgov < "$STOCK_DIR/${pname}.gov" 2>/dev/null
        read -r pscap < "$STOCK_DIR/${pname}.pscap" 2>/dev/null
        [ -n "$cgov" ] && w_raw "$p/scaling_governor" "$cgov"
        [ -n "$cmin" ] && w_raw "$p/scaling_min_freq" "$cmin"
        [ -n "$pscap" ] && w_raw "$p/scaling_max_freq" "$pscap"
    done
    if [ "$GPU_VENDOR" = "Adreno" ] && [ -d "$KGSL" ]; then
        w_raw "$KGSL/force_clk_on" "0"
        w_raw "$KGSL/force_bus_on" "0"
        w_raw "$KGSL/force_rail_on" "0"
        w_raw "$KGSL/force_no_nap" "0"
        w_raw "$KGSL/bus_split" "1"
        w_raw "$KGSL/throttling" "$GPU_STOCK_THROTTLE"
        w_raw "$KGSL/devfreq/adrenoboost" "0"
        [ -n "$GPU_STOCK_GOV" ] && w_raw "$KGSL/devfreq/governor" "$GPU_STOCK_GOV"
        w_raw "$KGSL/min_pwrlevel" "$GPU_LOWEST_LVL"
        w_raw "$KGSL/max_pwrlevel" "$GPU_PS_CAP_LVL"
        w_raw "$KGSL/default_pwrlevel" "$GPU_STOCK_DEF"
        [ -n "$GPU_MIN" ] && w_raw "$KGSL/devfreq/min_freq" "$GPU_MIN"
        [ -n "$GPU_PS_CAP" ] && w_raw "$KGSL/max_gpuclk" "$GPU_PS_CAP"
        [ -n "$GPU_PS_CAP" ] && w_raw "$KGSL/devfreq/max_freq" "$GPU_PS_CAP"
    elif [ -n "$GPU_DEVFREQ" ] && [ -n "$GPU_PS_CAP" ]; then
        chmod 0664 "$GPU_DEVFREQ/governor" "$GPU_DEVFREQ/min_freq" "$GPU_DEVFREQ/max_freq" 2>/dev/null
        [ -n "$GPU_STOCK_GOV" ] && w_raw "$GPU_DEVFREQ/governor" "$GPU_STOCK_GOV"
        [ -n "$GPU_MIN" ] && w_raw "$GPU_DEVFREQ/min_freq" "$GPU_MIN"
        w_raw "$GPU_DEVFREQ/max_freq" "$GPU_PS_CAP"
    fi
}

check_battery_drift() {
    for pname in $POLICIES; do
        p="$CPU_BASE/$pname"
        [ -d "$p" ] || continue
        pscap=""; cur_gov=""; cur_max=""
        read -r pscap < "$STOCK_DIR/${pname}.pscap" 2>/dev/null
        read -r cur_gov < "$p/scaling_governor" 2>/dev/null
        read -r cur_max < "$p/scaling_max_freq" 2>/dev/null
        [ "$cur_gov" = "performance" ] && return 1
        [ -n "$pscap" ] && [ -n "$cur_max" ] && [ "$cur_max" -gt "$pscap" ] 2>/dev/null && return 1
    done
    if [ "$GPU_VENDOR" = "Adreno" ] && [ -d "$KGSL" ]; then
        fclk=""; ggov=""
        read -r fclk < "$KGSL/force_clk_on" 2>/dev/null
        read -r ggov < "$KGSL/devfreq/governor" 2>/dev/null
        [ "$fclk" = "1" ] && return 1
        [ "$ggov" = "performance" ] && return 1
    fi
    return 0
}

lock_clocks_monster_peak() {
    mark_hw_dirty
    uncap_msm_perf
    chmod 0664 $CPU_LOCK_NODES $KGSL_LOCK_NODES 2>/dev/null
    CPU_MAX_LOCK_ONLY=""
    for pname in $POLICIES; do
        p="$CPU_BASE/$pname"
        cmax=""; mfloor=""; cgov=""
        read -r cmax < "$STOCK_DIR/${pname}.max" 2>/dev/null
        read -r mfloor < "$STOCK_DIR/${pname}.mfloor" 2>/dev/null
        read -r cgov < "$STOCK_DIR/${pname}.gov" 2>/dev/null
        [ -n "$cgov" ] && w_raw "$p/scaling_governor" "$cgov"
        [ -n "$cmax" ] && w_raw "$p/scaling_max_freq" "$cmax"
        [ -n "$mfloor" ] && w_raw "$p/scaling_min_freq" "$mfloor"
        CPU_MAX_LOCK_ONLY="$CPU_MAX_LOCK_ONLY $p/scaling_max_freq"
    done
    chmod 0444 $CPU_MAX_LOCK_ONLY 2>/dev/null

    if [ "$GPU_VENDOR" = "Adreno" ] && [ -d "$KGSL" ]; then
        w_raw "$KGSL/thermal_pwrlevel" "0"
        w_raw "$KGSL/throttling" "0"
        w_raw "$KGSL/bus_split" "1"
        w_raw "$KGSL/force_clk_on" "0"
        w_raw "$KGSL/force_bus_on" "0"
        w_raw "$KGSL/force_rail_on" "0"
        w_raw "$KGSL/force_no_nap" "0"
        w_raw "$KGSL/max_pwrlevel" "0"
        w_raw "$KGSL/min_pwrlevel" "$GPU_LOWEST_LVL"
        w_raw "$KGSL/default_pwrlevel" "$GPU_STOCK_DEF"
        w_raw "$KGSL/devfreq/adrenoboost" "1"
        [ -n "$GPU_MAX" ] && w_raw "$KGSL/max_gpuclk" "$GPU_MAX"
        [ -n "$GPU_MAX" ] && w_raw "$KGSL/devfreq/max_freq" "$GPU_MAX"
        [ -n "$GPU_MIN" ] && w_raw "$KGSL/devfreq/min_freq" "$GPU_MIN"
        chmod 0444 "$KGSL/thermal_pwrlevel" "$KGSL/throttling" "$KGSL/max_pwrlevel" "$KGSL/max_gpuclk" "$KGSL/devfreq/max_freq" 2>/dev/null
    elif [ "$GPU_VENDOR" = "MediaTek" ]; then
        w_raw /sys/module/ged/parameters/ged_boost_enable "1"
        w_raw /sys/module/ged/parameters/gpu_boost_enable "1"
        w_raw /sys/module/ged/parameters/gx_boost_on "1"
        if [ -n "$GPU_DEVFREQ" ] && [ -n "$GPU_MAX" ]; then
            chmod 0664 "$GPU_DEVFREQ/max_freq" "$GPU_DEVFREQ/min_freq" 2>/dev/null
            w_raw "$GPU_DEVFREQ/max_freq" "$GPU_MAX"
            [ -n "$GPU_M_FLOOR" ] && w_raw "$GPU_DEVFREQ/min_freq" "$GPU_M_FLOOR"
            chmod 0444 "$GPU_DEVFREQ/max_freq" 2>/dev/null
        fi
    fi
    set_bus_ddr_mode "max"
    set_ufs_mode "turbo"
    set_uclamp_mode "monster"
}

lock_clocks_overdrive_max() {
    mark_hw_dirty
    uncap_msm_perf
    chmod 0664 $CPU_LOCK_NODES $KGSL_LOCK_NODES 2>/dev/null
    for pname in $POLICIES; do
        p="$CPU_BASE/$pname"
        cmax=""
        read -r cmax < "$STOCK_DIR/${pname}.max" 2>/dev/null
        if [ "$CFG_CPU_GOV_PERF" = "1" ]; then
            avail_govs=""
            read -r avail_govs < "$p/scaling_available_governors" 2>/dev/null
            case " $avail_govs " in
                *" performance "*) w_raw "$p/scaling_governor" "performance" ;;
            esac
        fi
        [ -n "$cmax" ] && w_raw "$p/scaling_max_freq" "$cmax"
        [ -n "$cmax" ] && w_raw "$p/scaling_min_freq" "$cmax"
    done
    chmod 0444 $CPU_LOCK_NODES 2>/dev/null

    if [ "$CFG_GPU_MAX_LOCK" = "1" ]; then
        if [ "$GPU_VENDOR" = "Adreno" ] && [ -d "$KGSL" ]; then
            w_raw "$KGSL/thermal_pwrlevel" "0"
            w_raw "$KGSL/throttling" "0"
            w_raw "$KGSL/bus_split" "0"
            w_raw "$KGSL/force_clk_on" "1"
            w_raw "$KGSL/force_bus_on" "1"
            w_raw "$KGSL/force_rail_on" "1"
            w_raw "$KGSL/force_no_nap" "1"
            # Pin strictly to OPP 0 (highest frequency): max_pwrlevel=0 FIRST, then min_pwrlevel=0!
            w_raw "$KGSL/max_pwrlevel" "0"
            w_raw "$KGSL/min_pwrlevel" "0"
            w_raw "$KGSL/default_pwrlevel" "0"
            w_raw "$KGSL/devfreq/adrenoboost" "3"
            g_govs=""
            read -r g_govs < "$KGSL/devfreq/available_governors" 2>/dev/null
            case " $g_govs " in
                *" performance "*) w_raw "$KGSL/devfreq/governor" "performance" ;;
            esac
            [ -n "$GPU_MAX" ] && w_raw "$KGSL/max_gpuclk" "$GPU_MAX"
            [ -n "$GPU_MAX" ] && w_raw "$KGSL/devfreq/max_freq" "$GPU_MAX"
            [ -n "$GPU_MAX" ] && w_raw "$KGSL/devfreq/min_freq" "$GPU_MAX"
            chmod 0444 $KGSL_LOCK_NODES 2>/dev/null
        elif [ "$GPU_VENDOR" = "MediaTek" ]; then
            w_raw /sys/module/ged/parameters/ged_boost_enable "1"
            w_raw /sys/module/ged/parameters/gpu_boost_enable "1"
            w_raw /sys/module/ged/parameters/gx_boost_on "1"
            w_raw /proc/gpufreqv2/fix_target_opp_index "0"
            [ -n "$GPU_MAX" ] && w_raw /proc/gpufreq/gpufreq_opp_freq "$GPU_MAX"
            if [ -n "$GPU_DEVFREQ" ] && [ -n "$GPU_MAX" ]; then
                chmod 0664 "$GPU_DEVFREQ/governor" "$GPU_DEVFREQ/max_freq" "$GPU_DEVFREQ/min_freq" 2>/dev/null
                g_govs=""
                read -r g_govs < "$GPU_DEVFREQ/available_governors" 2>/dev/null
                case " $g_govs " in
                    *" performance "*) w_raw "$GPU_DEVFREQ/governor" "performance" ;;
                esac
                w_raw "$GPU_DEVFREQ/max_freq" "$GPU_MAX"
                w_raw "$GPU_DEVFREQ/min_freq" "$GPU_MAX"
                chmod 0444 "$GPU_DEVFREQ/governor" "$GPU_DEVFREQ/max_freq" "$GPU_DEVFREQ/min_freq" 2>/dev/null
            fi
        fi
    fi

    set_bus_ddr_mode "max"
    set_ufs_mode "turbo"
    set_uclamp_mode "overdrive"
}

# Comprehensive zero-fork drift guard: catches ANY CPU cap, GPU pwrlevel/clock drop, cooler rise, or FLA reset!
check_boost_drift() {
    mode="$1"
    for pname in $POLICIES; do
        p="$CPU_BASE/$pname"
        cmax=""; cur_max=""
        read -r cmax < "$STOCK_DIR/${pname}.max" 2>/dev/null
        [ -z "$cmax" ] && continue
        read -r cur_max < "$p/scaling_max_freq" 2>/dev/null
        if [ "$cur_max" != "$cmax" ]; then return 1; fi
        if [ "$mode" = "overdrive" ]; then
            cur_min=""
            read -r cur_min < "$p/scaling_min_freq" 2>/dev/null
            if [ "$cur_min" != "$cmax" ]; then return 1; fi
        fi
    done

    if [ "$CFG_THERMAL_BYPASS" = "1" ]; then
        if [ -e "$FAS_DIR/fla_enable" ]; then
            fl=""
            read -r fl < "$FAS_DIR/fla_enable" 2>/dev/null
            [ "$fl" != "0" ] && return 1
        fi
        for cs in $SOFT_COOLERS; do
            cv=""
            read -r cv < "$cs" 2>/dev/null
            [ -n "$cv" ] && [ "$cv" != "0" ] && return 1
        done
    fi

    if [ "$GPU_VENDOR" = "Adreno" ] && [ -d "$KGSL" ]; then
        tp=""; mxp=""
        read -r tp < "$KGSL/thermal_pwrlevel" 2>/dev/null
        read -r mxp < "$KGSL/max_pwrlevel" 2>/dev/null
        if [ "$tp" != "0" ] || [ "$mxp" != "0" ]; then return 1; fi
        if [ "$mode" = "overdrive" ] && [ "$CFG_GPU_MAX_LOCK" = "1" ]; then
            mnp=""; gclk=""
            read -r mnp < "$KGSL/min_pwrlevel" 2>/dev/null
            read -r gclk < "$KGSL/max_gpuclk" 2>/dev/null
            if [ "$mnp" != "0" ]; then return 1; fi
            if [ -n "$GPU_MAX" ] && [ "$gclk" != "$GPU_MAX" ]; then return 1; fi
        fi
    fi
    return 0
}

# ==============================================================================
# 3. Adreno GLES + Vulkan Driver Override Applier (Strict In-Game Scope, Auto-Cleared!)
# ==============================================================================
LAST_GPU_SIG="init"
LAST_APPLIED_DS="off"

set_adreno_qgl_pair() {
    if [ -z "$2" ]; then
        [ -n "$(getprop "ro.vendor.qcom.adreno.qgl.$1" 2>/dev/null)" ] && set_prop "ro.vendor.qcom.adreno.qgl.$1" ""
        [ -n "$(getprop "vendor.qcom.adreno.qgl.$1" 2>/dev/null)" ] && set_prop "vendor.qcom.adreno.qgl.$1" ""
    else
        set_prop "ro.vendor.qcom.adreno.qgl.$1" "$2"
        set_prop "vendor.qcom.adreno.qgl.$1" "$2"
    fi
}

clear_adreno_props_now() {
    [ "$GPU_VENDOR" != "Adreno" ] && return 0
    if [ "$LAST_GPU_SIG" != "off" ] && [ "$LAST_GPU_SIG" != "init" ]; then
        set_prop "debug.egl.force_msaa" "false"
        set_prop "debug.egl.swapinterval" ""
        set_adreno_qgl_pair "MaxSamples" ""
        set_adreno_qgl_pair "MaxTextureAnisotropy" ""
        set_adreno_qgl_pair "TextureFilteringQuality" ""
        set_adreno_qgl_pair "MipLodBias" ""
        set_adreno_qgl_pair "DisablePrivateProfileData" ""
        set_adreno_qgl_pair "ForceSwapInterval" ""
        set_adreno_qgl_pair "EsxParamValidationEnabled" ""
        LAST_GPU_SIG="off"
    fi
}

apply_downscale_selected() {
    g_ds="$1"
    [ "$g_ds" = "$LAST_APPLIED_DS" ] && return 0
    command -v cmd >/dev/null 2>&1 || return 0
    SEL_FOR_DS=$(read_selected_games | tr '\r' ' ')
    for dp in $SEL_FOR_DS; do
        if [ "$g_ds" != "off" ] && [ -n "$g_ds" ]; then
            cmd game downscale "$g_ds" "$dp" >/dev/null 2>&1 || cmd game set --downscale "$g_ds" "$dp" >/dev/null 2>&1
        else
            cmd game downscale disable "$dp" >/dev/null 2>&1 || cmd game set --downscale disable "$dp" >/dev/null 2>&1
        fi
    done
    LAST_APPLIED_DS="$g_ds"
}

apply_gpu_props_now() {
    g_ds="$CFG_GPU_DOWNSCALE"

    if [ "$GPU_VENDOR" != "Adreno" ] || [ "$CFG_GPU_OVERRIDE" != "1" ]; then
        clear_adreno_props_now
        apply_downscale_selected "$g_ds"
        return 0
    fi

    g_msaa="" g_aniso="" g_texq="" g_lod="" g_vrs="$CFG_GPU_AUTOVRS"
    g_vsync="$CFG_GPU_DISABLE_VSYNC" g_pval="$CFG_GPU_SKIP_PVAL"
    g_pkg=""

    case "$CFG_GPU_PRESET" in
        quality)     g_msaa="4"; g_aniso="8.0"; g_texq="Default"; g_lod="-1.0" ;;
        performance) g_msaa="1"; g_aniso="1.0"; g_texq="Fastest"; g_lod="1.0" ;;
        custom)
            [ "$CFG_GPU_MSAA" != "off" ] && g_msaa="$CFG_GPU_MSAA"
            [ "$CFG_GPU_ANISO" != "off" ] && g_aniso="$CFG_GPU_ANISO"
            [ "$CFG_GPU_TEXQ" != "App" ] && g_texq="$CFG_GPU_TEXQ"
            [ "$CFG_GPU_LOD" != "0.0" ] && g_lod="$CFG_GPU_LOD"
            ;;
        *) ;; # Balanced preset: leave app defaults untouched!
    esac

    tfile=""
    [ -f "$DE_GPU_CFG" ] && tfile="$DE_GPU_CFG"
    [ -z "$tfile" ] && [ -f "$CE_GPU_CFG" ] && tfile="$CE_GPU_CFG"
    if [ -n "$tfile" ]; then
        bcfg=""
        read -r bcfg < "$tfile" 2>/dev/null
        bcfg="${bcfg%$'\r'}"
        if [ -n "$bcfg" ] && [ "$bcfg" != "off" ] && [ "$bcfg" != "null" ]; then
            OLD_IFS="$IFS"; IFS='|'
            for kv in $bcfg; do
                case "$kv" in
                    pkg=*) g_pkg="${kv#pkg=}" ;;
                    msaa=*) [ -n "${kv#msaa=}" ] && g_msaa="${kv#msaa=}" ;;
                    aniso=*) [ -n "${kv#aniso=}" ] && g_aniso="${kv#aniso=}" ;;
                    texq=*) [ -n "${kv#texq=}" ] && g_texq="${kv#texq=}" ;;
                    lod=*) [ -n "${kv#lod=}" ] && g_lod="${kv#lod=}" ;;
                    vrs=*) g_vrs="${kv#vrs=}" ;;
                    vsync=*) g_vsync="${kv#vsync=}" ;;
                    pval=*) g_pval="${kv#pval=}" ;;
                    dsratio=*) [ -n "${kv#dsratio=}" ] && g_ds="${kv#dsratio=}" ;;
                esac
            done
            IFS="$OLD_IFS"
        fi
    fi

    sig="${g_msaa}|${g_aniso}|${g_texq}|${g_lod}|${g_vrs}|${g_vsync}|${g_pval}|${g_ds}|${g_pkg}"
    [ "$sig" = "$LAST_GPU_SIG" ] && return 0

    if [ "$g_msaa" = "2" ] || [ "$g_msaa" = "4" ]; then
        set_prop "debug.egl.force_msaa" "true"
    else
        set_prop "debug.egl.force_msaa" "false"
    fi
    set_adreno_qgl_pair "MaxSamples" "$g_msaa"
    set_adreno_qgl_pair "MaxTextureAnisotropy" "$g_aniso"
    set_adreno_qgl_pair "TextureFilteringQuality" "$g_texq"
    set_adreno_qgl_pair "MipLodBias" "$g_lod"
    if [ "$g_vrs" = "1" ]; then
        set_adreno_qgl_pair "DisablePrivateProfileData" "FALSE"
    else
        set_adreno_qgl_pair "DisablePrivateProfileData" "TRUE"
    fi
    if [ "$g_vsync" = "1" ]; then
        set_adreno_qgl_pair "ForceSwapInterval" "DisableVsync"
        set_prop "debug.egl.swapinterval" "0"
    else
        set_adreno_qgl_pair "ForceSwapInterval" ""
        set_prop "debug.egl.swapinterval" ""
    fi
    if [ "$g_pval" = "1" ]; then
        set_adreno_qgl_pair "EsxParamValidationEnabled" "FALSE"
    else
        set_adreno_qgl_pair "EsxParamValidationEnabled" ""
    fi

    apply_downscale_selected "$g_ds"
    LAST_GPU_SIG="$sig"
}

read_active_game_pkg() {
    p=$(settings get system current_game_package 2>/dev/null)
    p="${p%$'\r'}"
    [ "$p" = "null" ] && p=""
    if [ -z "$p" ]; then
        p=$(settings get global game_current_pkg 2>/dev/null)
        p="${p%$'\r'}"
        [ "$p" = "null" ] && p=""
    fi
    if [ -z "$p" ] && [ -f "$DE_GPU_CFG" ]; then
        line=""
        read -r line < "$DE_GPU_CFG" 2>/dev/null
        case "$line" in
            pkg=*) p="${line#pkg=}"; p="${p%%|*}" ;;
        esac
    fi
    echo "$p"
}

write_telemetry() {
    cpu_mhz=""
    for pname in $POLICIES; do
        cf=""
        read -r cf < "$CPU_BASE/$pname/scaling_cur_freq" 2>/dev/null
        [ -n "$cf" ] && cm=$(( cf / 1000 )) || cm=0
        if [ -n "$cpu_mhz" ]; then cpu_mhz="${cpu_mhz},${pname}:${cm}"; else cpu_mhz="${pname}:${cm}"; fi
    done
    gpu_mhz=0
    gpu_load=0
    if [ "$GPU_VENDOR" = "Adreno" ] && [ -d "$KGSL" ]; then
        gf=""
        read -r gf < "$KGSL/gpuclk" 2>/dev/null
        [ -n "$gf" ] && gpu_mhz=$(( gf / 1000000 ))
        gl=""
        read -r gl < "$KGSL/gpu_busy_percentage" 2>/dev/null
        gl="${gl//[!0-9]/}"
        [ -n "$gl" ] && gpu_load="$gl"
    elif [ -n "$GPU_DEVFREQ" ] && [ -f "$GPU_DEVFREQ/cur_freq" ]; then
        gf=""
        read -r gf < "$GPU_DEVFREQ/cur_freq" 2>/dev/null
        if [ -n "$gf" ]; then
            if [ "$gf" -gt 10000000 ]; then gpu_mhz=$(( gf / 1000000 ))
            elif [ "$gf" -gt 10000 ]; then gpu_mhz=$(( gf / 1000 ))
            else gpu_mhz="$gf"; fi
        fi
    elif [ "$GPU_VENDOR" = "MediaTek" ]; then
        if [ -f /sys/kernel/ged/hal/current_freqency ]; then
            gf=""
            read -r gf < /sys/kernel/ged/hal/current_freqency 2>/dev/null
            gf="${gf%% *}"
            case "$gf" in ''|*[!0-9]*) ;; *)
                if [ "$gf" -gt 10000 ]; then gpu_mhz=$(( gf / 1000 )); else gpu_mhz="$gf"; fi ;;
            esac
        fi
        if [ -f /sys/module/ged/parameters/gpu_loading ]; then
            gl=""
            read -r gl < /sys/module/ged/parameters/gpu_loading 2>/dev/null
            gl="${gl//[!0-9]/}"
            [ -n "$gl" ] && gpu_load="$gl"
        fi
    fi
    printf "pid=%s\nstate=%s\nthermal=%s\nprofile=%s\ngame_mode=%s\nactive_pkg=%s\nsynced_games=%s\nsoc=%s\nmodel=%s\nos=%s\ngpu_vendor=%s\ncpu_mhz=%s\ngpu_mhz=%s\ngpu_load=%s\nbatt_c10=%s\ncpu_c=%s\n" \
        "$$" "$CUR_STATE" "$THERMAL_STATE" "$CFG_PERF_PROFILE" "$GAME_MODE" "$ACTIVE_PKG" "$SYNCED_COUNT" \
        "$SOC_MODEL" "$DEVICE_MODEL" "$OS_VER" "$GPU_VENDOR" "$cpu_mhz" "$gpu_mhz" "$gpu_load" "$BTEMP" "$CTEMP" \
        > "${STATUS_FILE}.tmp" 2>/dev/null
    mv -f "${STATUS_FILE}.tmp" "$STATUS_FILE" 2>/dev/null
    chmod 0644 "$STATUS_FILE" 2>/dev/null
}

# ==============================================================================
# 4. Auto-Lifecycle Startup, Clean Exit Trap & Main Reactive Loop
# ==============================================================================
SYNCED_COUNT=0
THERMAL_STATE="stock"
CUR_STATE="GAME_BALANCED"
GAME_MODE=0
ACTIVE_PKG=""
BTEMP=350
CTEMP=42
TICK=0
IDLE_TICKS=0
STARTUP_GRACE_TICKS=2
PROPS_SYNCED=0
THERMAL_TRIPPED=0

cleanup_and_exit() {
    restore_stock_everything
    clear_adreno_props_now
    CUR_STATE="OFF"
    THERMAL_STATE="stock"
    GAME_MODE=0
    ACTIVE_PKG=""
    BTEMP=$(get_batt_temp_c10)
    CTEMP=$(get_max_cpu_temp_c)
    printf "pid=\nstate=OFF\nthermal=stock\nprofile=%s\ngame_mode=0\nactive_pkg=\nsynced_games=%s\nsoc=%s\nmodel=%s\nos=%s\ngpu_vendor=%s\ncpu_mhz=\ngpu_mhz=0\ngpu_load=0\nbatt_c10=%s\ncpu_c=%s\n" \
        "$CFG_PERF_PROFILE" "$SYNCED_COUNT" \
        "$SOC_MODEL" "$DEVICE_MODEL" "$OS_VER" "$GPU_VENDOR" "$BTEMP" "$CTEMP" \
        > "${STATUS_FILE}.tmp" 2>/dev/null
    mv -f "${STATUS_FILE}.tmp" "$STATUS_FILE" 2>/dev/null
    chmod 0644 "$STATUS_FILE" 2>/dev/null
    cur_pid=""
    [ -f "$PIDFILE" ] && read -r cur_pid < "$PIDFILE" 2>/dev/null
    if [ "$cur_pid" = "$$" ] || [ -z "$cur_pid" ] || ! kill -0 "$cur_pid" 2>/dev/null; then
        rm -f "$PIDFILE" 2>/dev/null
    fi
    exit 0
}

trap cleanup_and_exit TERM INT

load_config

# Live whitelist/props sync without touching running engine daemon
if [ "$1" = "--sync-whitelists" ]; then
    apply_capability_props
    sync_selected_whitelists_and_profiles
    apply_downscale_selected "$CFG_GPU_DOWNSCALE"
    exit 0
fi

# One-shot config/props/profile sync mode (fast boot/settings sync without leaving a daemon running)
if [ "$1" = "--sync-only" ]; then
    if [ -f "$PIDFILE" ]; then
        OLD_PID=""
        read -r OLD_PID < "$PIDFILE" 2>/dev/null
        if [ -n "$OLD_PID" ] && [ "$OLD_PID" != "$$" ]; then
            kill -TERM "$OLD_PID" 2>/dev/null
            sleep 0.3 2>/dev/null || true
        fi
        rm -f "$PIDFILE" 2>/dev/null
    fi
    apply_capability_props
    sync_selected_whitelists_and_profiles
    apply_downscale_selected "$CFG_GPU_DOWNSCALE"
    if has_boost_residue; then
        restore_stock_everything force
    else
        DIRTY_HW=0
    fi
    cleanup_and_exit
fi

while true; do
    load_config

    TICK=$(( TICK + 1 ))
    if [ "$TICK" -eq 2 ] && [ "$PROPS_SYNCED" = "0" ]; then
        apply_capability_props
        sync_selected_whitelists_and_profiles
        PROPS_SYNCED=1
    elif [ $(( TICK % 25 )) -eq 0 ]; then
        sync_selected_whitelists_and_profiles
    fi

    BTEMP=$(get_batt_temp_c10)
    CTEMP=$(get_max_cpu_temp_c)

    # STRICT AUTO-LIFECYCLE GATE:
    # Engine ONLY runs while an Ultra Game Mode app is active (is_game_mode=1) and screen is ON.
    GAME_MODE=$(settings get system is_game_mode 2>/dev/null)
    GAME_MODE="${GAME_MODE%$'\r'}"
    [ "$GAME_MODE" != "1" ] && GAME_MODE=0

    if [ "$GAME_MODE" != "1" ] || ! is_screen_on; then
        if [ "$DIRTY_HW" = "1" ] || [ "$THERMAL_STATE" != "stock" ] || has_boost_residue; then
            restore_stock_everything force
            CUR_STATE="GAME_BALANCED"
        fi
        ACTIVE_PKG=""
        IDLE_TICKS=$(( IDLE_TICKS + 1 ))
        if [ "$TICK" -gt "$STARTUP_GRACE_TICKS" ] && [ "$IDLE_TICKS" -ge 2 ]; then
            cleanup_and_exit
        fi
        if ! is_screen_on && [ "$IDLE_TICKS" -ge 1 ]; then
            cleanup_and_exit
        fi
        write_telemetry
        sleep 2
        continue
    fi

    IDLE_TICKS=0

    ACTIVE_PKG=$(read_active_game_pkg)
    SIDEBAR_MODE=$(settings get global ugm_sidebar_mode 2>/dev/null)
    SIDEBAR_MODE="${SIDEBAR_MODE%$'\r'}"
    [ "$SIDEBAR_MODE" = "null" ] && SIDEBAR_MODE=""
    GAME_PLUS=$(settings get system game_plus_mode_key 2>/dev/null)
    GAME_PLUS="${GAME_PLUS%$'\r'}"
    PWR_MODE=$(settings get secure power_save_type 2>/dev/null)
    PWR_MODE="${PWR_MODE%$'\r'}"
    if [ -z "$PWR_MODE" ] || [ "$PWR_MODE" = "null" ]; then
        PWR_MODE=$(settings get system power_save_type 2>/dev/null)
        PWR_MODE="${PWR_MODE%$'\r'}"
    fi

    # Exact sidebar mode resolution:
    #  - Battery Saver -> BATTERY_LOW
    #  - Balanced      -> GAME_BALANCED (100% stock Balanced — untouched or fully restored!)
    #  - MONSTER+      -> Full unthrottled OVERDRIVE (or MONSTER_PLUS if Dynamic Peak selected)
    EFFECTIVE_SIDEBAR="balanced"
    if [ "$SIDEBAR_MODE" = "monster_plus" ]; then
        EFFECTIVE_SIDEBAR="monster_plus"
    elif [ "$SIDEBAR_MODE" = "battery" ]; then
        EFFECTIVE_SIDEBAR="battery"
    elif [ "$SIDEBAR_MODE" = "balanced" ]; then
        EFFECTIVE_SIDEBAR="balanced"
    else
        if [ "$GAME_PLUS" = "1" ]; then
            EFFECTIVE_SIDEBAR="monster_plus"
        else
            case "$PWR_MODE" in
                5|6|7|8) EFFECTIVE_SIDEBAR="monster_plus" ;;
                2)       EFFECTIVE_SIDEBAR="battery" ;;
                *)       EFFECTIVE_SIDEBAR="balanced" ;;
            esac
        fi
    fi

    TARGET="GAME_BALANCED"
    if [ "$EFFECTIVE_SIDEBAR" = "battery" ]; then
        TARGET="BATTERY_LOW"
    elif [ "$EFFECTIVE_SIDEBAR" = "monster_plus" ]; then
        if [ "$CFG_PERF_PROFILE" = "monster" ]; then
            TARGET="MONSTER_PLUS"
        else
            TARGET="OVERDRIVE"
        fi
    else
        TARGET="GAME_BALANCED"
    fi

    # Optional one-shot RAM cache clean on first tick of game entry
    if [ "$TICK" -eq 1 ] && [ "$CFG_RAM_CLEAN_LAUNCH" = "1" ]; then
        sync 2>/dev/null
        echo 3 > /proc/sys/vm/drop_caches 2>/dev/null
    fi

    # Real Emergency Thermal Cutoff Guard (CPU & Battery) with hysteresis
    CUTOFF_C="${CFG_THERMAL_CUTOFF_C:-90}"
    case "$CUTOFF_C" in ''|*[!0-9]*) CUTOFF_C=90 ;; esac
    [ "$CUTOFF_C" -gt 95 ] && CUTOFF_C=95
    [ "$CUTOFF_C" -lt 75 ] && CUTOFF_C=75
    BATT_CUT_C10="${CFG_BATT_CUTOFF_C10:-460}"

    if [ "$CTEMP" -ge "$CUTOFF_C" ] || [ "$BTEMP" -ge "$BATT_CUT_C10" ]; then
        if [ "$THERMAL_TRIPPED" = "0" ]; then
            restore_stock_everything force
            THERMAL_TRIPPED=1
            CUR_STATE="THERMAL_SAFE"
        fi
    elif [ "$THERMAL_TRIPPED" = "1" ]; then
        if [ "$CTEMP" -le $(( CUTOFF_C - 10 )) ] && [ "$BTEMP" -le $(( BATT_CUT_C10 - 35 )) ]; then
            THERMAL_TRIPPED=0
        fi
    fi

    if [ "$THERMAL_TRIPPED" = "1" ]; then
        write_telemetry
        sleep 2
        continue
    fi

    case "$TARGET" in
        OVERDRIVE)
            if [ "$CFG_THERMAL_BYPASS" = "1" ] && [ "$THERMAL_STATE" != "bypass" ]; then
                disable_all_thermal_control
                THERMAL_STATE="bypass"
            elif [ "$CFG_THERMAL_BYPASS" != "1" ] && [ "$THERMAL_STATE" != "stock" ]; then
                restore_all_thermal_control
                THERMAL_STATE="stock"
            fi
            if [ "$CUR_STATE" != "OVERDRIVE" ]; then
                lock_clocks_overdrive_max
            elif ! check_boost_drift "overdrive"; then
                [ "$CFG_THERMAL_BYPASS" = "1" ] && disable_all_thermal_control
                lock_clocks_overdrive_max
            fi
            boost_foreground_game_pid "$ACTIVE_PKG"
            CUR_STATE="OVERDRIVE"
            ;;
        MONSTER_PLUS)
            if [ "$CFG_THERMAL_BYPASS" = "1" ] && [ "$THERMAL_STATE" != "bypass" ]; then
                disable_all_thermal_control
                THERMAL_STATE="bypass"
            elif [ "$CFG_THERMAL_BYPASS" != "1" ] && [ "$THERMAL_STATE" != "stock" ]; then
                restore_all_thermal_control
                THERMAL_STATE="stock"
            fi
            if [ "$CUR_STATE" != "MONSTER_PLUS" ]; then
                lock_clocks_monster_peak
            elif ! check_boost_drift "monster"; then
                [ "$CFG_THERMAL_BYPASS" = "1" ] && disable_all_thermal_control
                lock_clocks_monster_peak
            fi
            boost_foreground_game_pid "$ACTIVE_PKG"
            CUR_STATE="MONSTER_PLUS"
            ;;
        BATTERY_LOW)
            if [ "$CUR_STATE" != "BATTERY_LOW" ] || ! check_battery_drift; then
                apply_battery_low
                CUR_STATE="BATTERY_LOW"
            fi
            ;;
        *)
            # Balanced: strictly stock! Restores immediately if coming from boost/battery OR if any boost residue exists.
            if [ "$CUR_STATE" != "GAME_BALANCED" ] || [ "$DIRTY_HW" = "1" ] || [ "$THERMAL_STATE" != "stock" ] || has_boost_residue; then
                restore_stock_everything force
            fi
            CUR_STATE="GAME_BALANCED"
            ;;
    esac

    write_telemetry
    apply_gpu_props_now
    sleep 1.5 2>/dev/null || sleep 2
done

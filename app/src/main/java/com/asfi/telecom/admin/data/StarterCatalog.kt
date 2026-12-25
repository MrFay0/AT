package com.asfi.telecom.admin.data

import com.asfi.telecom.admin.R
import com.asfi.telecom.admin.model.Coupon
import com.asfi.telecom.admin.model.Deal
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.model.Product
import com.asfi.telecom.admin.model.ProductCost
import com.asfi.telecom.admin.model.PromoBanner
import com.asfi.telecom.admin.model.RepairService

/**
 * Exact starter catalog ported from src/data/catalogAssets.ts.
 */
object StarterCatalog {
    fun resolveDrawableRes(imageUrl: String): Int {
        return when (imageUrl) {
            "key:fast_charger" -> R.drawable.img_fast_charger
            "key:earphones" -> R.drawable.img_earphones
            "key:memory_card" -> R.drawable.img_memory_card
            "key:battery" -> R.drawable.img_battery
            "key:sim_packs" -> R.drawable.img_sim_packs
            else -> R.drawable.img_fast_charger
        }
    }

    fun productsWithCosts(): Pair<List<Product>, List<ProductCost>> {
        val now = FormatUtil.nowIsoTimestamp()
        val products = listOf(
            Product(
                id = "prod-fast-charger-33w",
                nameEn = "33W USB-C Fast Charger & Braided Cable",
                nameBn = "৩৩ ওয়াট ফাস্ট চার্জার ও টাইপ-সি ক্যাবল",
                category = "chargers",
                brand = "Anker / Oraimo",
                compareAtPrice = 780.0,
                descriptionEn = "Safe high-speed PD wall adapter with durable 1m braided Type-C cable and surge protection.",
                descriptionBn = "সুরক্ষিত হাই-স্পিড চার্জার এডাপ্টার এবং টেকসই ব্রেইডেড টাইপ-সি ক্যাবল।",
                price = 650.0,
                costPrice = 0.0,
                stock = 18,
                imageUrl = "key:fast_charger",
                sku = "AT-330650",
                priceCode = "BB5",
                active = true,
                createdAtIso = now,
                updatedAtIso = now
            ),
            Product(
                id = "prod-tws-earbuds",
                nameEn = "Wireless Earbuds & Hands-Free Audio",
                nameBn = "ওয়্যারলেস ইয়ারবাডস ও হেডফোন",
                category = "headphones",
                brand = "Remax / Lenovo",
                compareAtPrice = 1200.0,
                descriptionEn = "Clear call mic, deep bass acoustic drivers, and pocket charging case for daily use.",
                descriptionBn = "স্পষ্ট ভয়েস কল, ডিপ বেস এবং লং ব্যাকআপ চার্জিং কেসসহ হেডফোন।",
                price = 950.0,
                costPrice = 0.0,
                stock = 12,
                imageUrl = "key:earphones",
                sku = "AT-200950",
                priceCode = "BE5",
                active = true,
                createdAtIso = now,
                updatedAtIso = now
            ),
            Product(
                id = "prod-microsd-64gb",
                nameEn = "64GB High-Speed MicroSD Memory Card",
                nameBn = "৬৪ জিবি হাই-স্পিড মেমোরি কার্ড",
                category = "memory_cards",
                brand = "SanDisk",
                compareAtPrice = 650.0,
                descriptionEn = "Class 10 UHS-I microSDXC card with SD adapter for smartphones, cameras, and MP3 players.",
                descriptionBn = "স্মার্টফোন ও বাটন ফোনের জন্য ক্লাস-১০ হাই-স্পিড ৬৪ জিবি মেমোরি কার্ড।",
                price = 550.0,
                costPrice = 0.0,
                stock = 25,
                imageUrl = "key:memory_card",
                sku = "AT-640550",
                priceCode = "BA5",
                active = true,
                createdAtIso = now,
                updatedAtIso = now
            ),
            Product(
                id = "prod-liion-battery",
                nameEn = "Original Grade Smartphone Replacement Battery",
                nameBn = "অরিজিনাল গ্রেড মোবাইল ব্যাটারি",
                category = "batteries",
                brand = "Asfi Original Grade",
                compareAtPrice = 1050.0,
                descriptionEn = "Tested lithium-ion replacement battery (Samsung, Xiaomi, Realme, Vivo, Oppo) with warranty.",
                descriptionBn = "স্যামসাং, শাওমি, রিয়েলমি, ভিভো ও অপো ফোনের পরীক্ষিত লিথিয়াম ব্যাটারি।",
                price = 850.0,
                costPrice = 0.0,
                stock = 15,
                imageUrl = "key:battery",
                sku = "AT-400850",
                priceCode = "BD5",
                active = true,
                createdAtIso = now,
                updatedAtIso = now
            ),
            Product(
                id = "prod-sim-minute-mb",
                nameEn = "All-SIM Minute & MB Bundle Card (GP / Robi / BL)",
                nameBn = "সকল সিমের মিনিট ও এমবি কার্ড",
                category = "sim_cards",
                brand = "GP / Robi / BL",
                descriptionEn = "Instant top-up, minute bundles, and high-value internet MB cards for GP, Robi, BL & Airtel.",
                descriptionBn = "গ্রামীণফোন, রবি, বাংলালিংক ও এয়ারটেল সিমের মিনিট ও ইন্টারনেট এমবি প্যাকেজ কার্ড।",
                price = 199.0,
                costPrice = 0.0,
                stock = 60,
                imageUrl = "key:sim_packs",
                sku = "AT-100200",
                priceCode = "AC0",
                active = true,
                createdAtIso = now,
                updatedAtIso = now
            ),
            Product(
                id = "prod-braided-cable-glass",
                nameEn = "Fast Charging Cable & 9H Gorilla Glass Pack",
                nameBn = "ফাস্ট চার্জিং ক্যাবল ও গ্লাস প্রোটেক্টর",
                category = "accessories",
                brand = "Baseus",
                compareAtPrice = 350.0,
                descriptionEn = "Reinforced Type-C / Micro-USB cable bundled with edge-to-edge tempered screen glass.",
                descriptionBn = "মজবুত চার্জিং ক্যাবল এবং স্ক্রিন প্রোটেক্টর গ্লাস কম্বো।",
                price = 280.0,
                costPrice = 0.0,
                stock = 34,
                imageUrl = "key:accessories",
                sku = "AT-500280",
                priceCode = "AC8",
                active = true,
                createdAtIso = now,
                updatedAtIso = now
            )
        )
        val costs = listOf(
            ProductCost("prod-fast-charger-33w", 440.0, "mrfay.fahim@gmail.com", now),
            ProductCost("prod-tws-earbuds", 680.0, "mrfay.fahim@gmail.com", now),
            ProductCost("prod-microsd-64gb", 390.0, "mrfay.fahim@gmail.com", now),
            ProductCost("prod-liion-battery", 580.0, "mrfay.fahim@gmail.com", now),
            ProductCost("prod-sim-minute-mb", 185.0, "mrfay.fahim@gmail.com", now),
            ProductCost("prod-braided-cable-glass", 150.0, "mrfay.fahim@gmail.com", now)
        )
        return products to costs
    }

    fun services(): List<RepairService> = listOf(
        RepairService(
            id = "srv-display-touch",
            titleEn = "Display & Touch Screen Replacement",
            titleBn = "ডিসপ্লে ও টাচ স্ক্রিন পরিবর্তন",
            category = "display",
            descriptionEn = "Precision LCD/AMOLED assembly swap with dust-free sealing and full touch calibration.",
            descriptionBn = "অরিজিনাল মানের এলসিডি/অ্যামোলেড ডিসপ্লে ও টাচ স্ক্রিন নিখুঁতভাবে পরিবর্তন।",
            estimatedPrice = 1500.0,
            turnaroundEn = "1–2 Hours",
            turnaroundBn = "১–২ ঘণ্টা"
        ),
        RepairService(
            id = "srv-charging-ic",
            titleEn = "Charging Port & Fast Charge IC Repair",
            titleBn = "চার্জিং পোর্ট ও আইসি মেরামত",
            category = "charging",
            descriptionEn = "Type-C / Micro-USB connector replacement and charging IC micro-soldering diagnostics.",
            descriptionBn = "টাইপ-সি / মাইক্রো পোর্ট ও চার্জিং আইসি মাইক্রো-সোল্ডারিং রিপেয়ার।",
            estimatedPrice = 450.0,
            turnaroundEn = "45–90 Mins",
            turnaroundBn = "৪৫–৯০ মিনিট"
        ),
        RepairService(
            id = "srv-battery-swap",
            titleEn = "Battery Replacement & Health Check",
            titleBn = "ব্যাটারি পরিবর্তন ও হেলথ চেক",
            category = "battery",
            descriptionEn = "Safe battery replacement with voltage check and drain diagnostics.",
            descriptionBn = "নিরাপদ ব্যাটারি পরিবর্তন এবং ভোল্টেজ ও ব্যাকআপ পরীক্ষা।",
            estimatedPrice = 850.0,
            turnaroundEn = "30–45 Mins",
            turnaroundBn = "৩০–৪৫ মিনিট"
        ),
        RepairService(
            id = "srv-motherboard-lab",
            titleEn = "Motherboard & Dead Phone Micro-Soldering",
            titleBn = "মাদারবোর্ড ও ডেড ফোন মাইক্রো-সোল্ডারিং",
            category = "motherboard",
            descriptionEn = "Microscope-level CPU/PMIC reballing, water damage recovery, and short-circuit repair.",
            descriptionBn = "মাইক্রোস্কোপ ল্যাবে ডেড ফোন, শর্ট সার্কিট ও ওয়াটার ড্যামেজ মেরামত।",
            estimatedPrice = 1200.0,
            turnaroundEn = "Same / Next Day",
            turnaroundBn = "একই/পরদিন"
        )
    )

    fun deals(): List<Deal> = listOf(
        Deal(
            id = "deal-charger-33w",
            titleEn = "33W Fast Charger Flash Drop",
            titleBn = "৩৩ ওয়াট ফাস্ট চার্জার ফ্ল্যাশ অফার",
            productId = "prod-fast-charger-33w",
            dealPrice = 540.0,
            originalPrice = 780.0,
            discountPercent = 31.0,
            endsAt = FormatUtil.futureIsoDateTime(72),
            badgeTextEn = "FLASH DEAL",
            badgeTextBn = "ফ্ল্যাশ ডিল"
        ),
        Deal(
            id = "deal-earbuds-weekend",
            titleEn = "TWS Wireless Earbuds Special",
            titleBn = "ওয়্যারলেস ইয়ারবাডস স্পেশাল ছাড়",
            productId = "prod-tws-earbuds",
            dealPrice = 790.0,
            originalPrice = 1200.0,
            discountPercent = 34.0,
            endsAt = FormatUtil.futureIsoDateTime(96),
            badgeTextEn = "HOT OFFER",
            badgeTextBn = "হট অফার"
        )
    )

    fun banners(): List<PromoBanner> = listOf(
        PromoBanner(
            id = "ban-main-deals",
            titleEn = "Genuine Fast Chargers & Audio Deals",
            titleBn = "অরিজিনাল ফাস্ট চার্জার ও ইয়ারবাডসে বিশেষ ছাড়",
            subtitleEn = "Up to 34% off in-shop & cash on delivery across Siddhirganj.",
            subtitleBn = "সিদ্ধিরগঞ্জে দোকান থেকে সংগ্রহ বা ক্যাশ অন ডেলিভারিতে ৩৪% পর্যন্ত ছাড়।",
            ctaLabelEn = "Shop Deals",
            ctaLabelBn = "অফার দেখুন",
            targetPage = "offers",
            accentTheme = "navy_gold",
            sortOrder = 1
        ),
        PromoBanner(
            id = "ban-microscope-lab",
            titleEn = "Same-Day Microscope Repair Lab",
            titleBn = "একই দিনে মাইক্রোস্কোপ মোবাইল সার্ভিসিং",
            subtitleEn = "Display, charging IC, battery & motherboard repair with warranty.",
            subtitleBn = "ডিসপ্লে, চার্জিং আইসি, ব্যাটারি ও মাদারবোর্ড রিপেয়ার ওয়ারেন্টিসহ।",
            ctaLabelEn = "Book Repair",
            ctaLabelBn = "বুক করুন",
            targetPage = "repairs",
            accentTheme = "emerald",
            sortOrder = 2
        )
    )

    fun coupons(): List<Coupon> = listOf(
        Coupon(
            id = "ASFI10",
            code = "ASFI10",
            discountType = "percent",
            discountValue = 10.0,
            minOrderAmount = 500.0,
            maxDiscount = 200.0,
            expiresAt = FormatUtil.futureIsoDate(45),
            descriptionEn = "10% off orders ৳500+ (max ৳200)",
            descriptionBn = "৳৫০০+ অর্ডারে ১০% ছাড় (সর্বোচ্চ ৳২০০)"
        ),
        Coupon(
            id = "SAVE50",
            code = "SAVE50",
            discountType = "flat",
            discountValue = 50.0,
            minOrderAmount = 300.0,
            maxDiscount = 50.0,
            expiresAt = FormatUtil.futureIsoDate(30),
            descriptionEn = "Flat ৳50 off on accessories ৳300+",
            descriptionBn = "৳৩০০+ এক্সেসরিজ অর্ডারে ফ্ল্যাট ৳৫০ ছাড়"
        )
    )
}

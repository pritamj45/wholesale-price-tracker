package com.ratebook.app.data.demo

import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseRecord
import com.ratebook.app.domain.models.PurchaseUnit
import java.time.LocalDate

data class DemoSeedItem(
    val product: Product,
    val purchases: List<DemoPurchaseSpec>
)

data class DemoPurchaseSpec(
    val daysAgo: Long,
    val costPaise: Long,
    val unit: PurchaseUnit,
    val supplierName: String,
    val invoiceRef: String
)

object DemoDataset {

    fun buildSeedItems(today: LocalDate = LocalDate.now()): List<DemoSeedItem> {
        fun item(
            name: String,
            brand: String,
            pack: String,
            unit: PurchaseUnit,
            aliases: String,
            vararg specs: DemoPurchaseSpec
        ): DemoSeedItem = DemoSeedItem(
            product = Product(
                name = name,
                brandOrGrade = brand,
                packSize = pack,
                defaultUnit = unit,
                aliases = aliases,
                isDemo = true
            ),
            purchases = specs.toList()
        )

        return listOf(
            item(
                "Toor Dal", "Fatka Unpolished", "30 kg bag", PurchaseUnit.KILOGRAM,
                "Arhar Dal, Toor, Tuvar",
                DemoPurchaseSpec(2, 11200, PurchaseUnit.KILOGRAM, "Mahalaxmi Agro", "INV-2041"),
                DemoPurchaseSpec(10, 10800, PurchaseUnit.KILOGRAM, "Patel Pulses", "INV-1988"),
                DemoPurchaseSpec(22, 11600, PurchaseUnit.KILOGRAM, "Mahalaxmi Agro", "INV-1910")
            ),
            item(
                "Moong Dal", "Mogar Grade A", "30 kg bag", PurchaseUnit.KILOGRAM,
                "Moong, Green Gram, Mung",
                DemoPurchaseSpec(4, 9800, PurchaseUnit.KILOGRAM, "Patel Pulses", "INV-2012"),
                DemoPurchaseSpec(18, 9550, PurchaseUnit.KILOGRAM, "Shree Traders", "INV-1934")
            ),
            item(
                "Chana Dal", "Bold Sortex", "30 kg bag", PurchaseUnit.KILOGRAM,
                "Bengal Gram, Chana",
                DemoPurchaseSpec(3, 7400, PurchaseUnit.KILOGRAM, "Mahalaxmi Agro", "INV-2025"),
                DemoPurchaseSpec(15, 7250, PurchaseUnit.KILOGRAM, "Patel Pulses", "INV-1950")
            ),
            item(
                "Urad Dal", "Gota White", "30 kg bag", PurchaseUnit.KILOGRAM,
                "Black Gram, Urad",
                DemoPurchaseSpec(5, 10500, PurchaseUnit.KILOGRAM, "Shree Traders", "INV-2001"),
                DemoPurchaseSpec(19, 10700, PurchaseUnit.KILOGRAM, "Mahalaxmi Agro", "INV-1921")
            ),
            item(
                "Masoor Dal", "Malka Red", "30 kg bag", PurchaseUnit.KILOGRAM,
                "Red Lentil, Masoor",
                DemoPurchaseSpec(6, 7800, PurchaseUnit.KILOGRAM, "Patel Pulses", "INV-1994"),
                DemoPurchaseSpec(20, 7600, PurchaseUnit.KILOGRAM, "Shree Traders", "INV-1915")
            ),
            item(
                "Basmati Rice", "1121 Steam", "25 kg bag", PurchaseUnit.BAG,
                "Basmati, Biryani Rice",
                DemoPurchaseSpec(1, 245000, PurchaseUnit.BAG, "Kaveri Mills", "INV-2050"),
                DemoPurchaseSpec(14, 240000, PurchaseUnit.BAG, "Punjab Grains", "INV-1960")
            ),
            item(
                "Kolam Rice", "Surti Wada", "25 kg bag", PurchaseUnit.BAG,
                "Kolam, Steam Kolam",
                DemoPurchaseSpec(3, 142000, PurchaseUnit.BAG, "Kaveri Mills", "INV-2029"),
                DemoPurchaseSpec(17, 139000, PurchaseUnit.BAG, "Shree Traders", "INV-1940")
            ),
            item(
                "Wheat Flour", "Chakki Atta", "50 kg bag", PurchaseUnit.BAG,
                "Atta, Gehu Atta",
                DemoPurchaseSpec(2, 168000, PurchaseUnit.BAG, "Annapurna Mills", "INV-2040"),
                DemoPurchaseSpec(16, 165000, PurchaseUnit.BAG, "Annapurna Mills", "INV-1945")
            ),
            item(
                "Sugar", "M-30 Crystal", "50 kg bag", PurchaseUnit.BAG,
                "Shakkar, Cheeni",
                DemoPurchaseSpec(1, 202000, PurchaseUnit.BAG, "Deccan Sugar", "INV-2052"),
                DemoPurchaseSpec(12, 199000, PurchaseUnit.BAG, "Deccan Sugar", "INV-1975")
            ),
            item(
                "Jaggery", "Kolhapur Block", "10 kg box", PurchaseUnit.KILOGRAM,
                "Gud, Gul",
                DemoPurchaseSpec(7, 4600, PurchaseUnit.KILOGRAM, "Sahyadri Foods", "INV-1990"),
                DemoPurchaseSpec(25, 4400, PurchaseUnit.KILOGRAM, "Sahyadri Foods", "INV-1899")
            ),
            item(
                "Edible Oil", "Sunflower 1L Pouch", "12x1L carton", PurchaseUnit.CARTON,
                "Refined Oil, Sunflower Oil, Tel",
                DemoPurchaseSpec(2, 162000, PurchaseUnit.CARTON, "Metro Distributors", "INV-2044"),
                DemoPurchaseSpec(13, 158000, PurchaseUnit.CARTON, "Metro Distributors", "INV-1968")
            ),
            item(
                "Mustard Oil", "Kachi Ghani 1L", "12x1L carton", PurchaseUnit.CARTON,
                "Sarson Tel, Rai Tel",
                DemoPurchaseSpec(4, 186000, PurchaseUnit.CARTON, "Metro Distributors", "INV-2018"),
                DemoPurchaseSpec(21, 182000, PurchaseUnit.CARTON, "Rathi Agencies", "INV-1912")
            ),
            item(
                "Tea", "CTC Dust 250g", "20 pkt carton", PurchaseUnit.PACKET,
                "Chai Patti, Tea Powder",
                DemoPurchaseSpec(5, 6800, PurchaseUnit.PACKET, "Assam Tea Depot", "INV-2005"),
                DemoPurchaseSpec(23, 6650, PurchaseUnit.PACKET, "Assam Tea Depot", "INV-1904")
            ),
            item(
                "Salt", "Iodized 1kg", "25 kg bag", PurchaseUnit.PACKET,
                "Namak, Tata Salt",
                DemoPurchaseSpec(6, 2100, PurchaseUnit.PACKET, "Rathi Agencies", "INV-1997"),
                DemoPurchaseSpec(28, 2050, PurchaseUnit.PACKET, "Rathi Agencies", "INV-1885")
            ),
            item(
                "Poha", "Thick Indori", "25 kg bag", PurchaseUnit.KILOGRAM,
                "Flattened Rice, Chivda",
                DemoPurchaseSpec(4, 4800, PurchaseUnit.KILOGRAM, "Shree Traders", "INV-2016"),
                DemoPurchaseSpec(18, 4650, PurchaseUnit.KILOGRAM, "Patel Pulses", "INV-1935")
            ),
            item(
                "Besan", "Fine Chana Besan", "25 kg bag", PurchaseUnit.KILOGRAM,
                "Gram Flour, Chickpea Flour",
                DemoPurchaseSpec(3, 8400, PurchaseUnit.KILOGRAM, "Annapurna Mills", "INV-2028"),
                DemoPurchaseSpec(15, 8200, PurchaseUnit.KILOGRAM, "Annapurna Mills", "INV-1952")
            ),
            item(
                "Soap", "Bath Bar 100g", "72 pc carton", PurchaseUnit.CARTON,
                "Nahan Sabun, Bath Soap",
                DemoPurchaseSpec(8, 198000, PurchaseUnit.CARTON, "Metro Distributors", "INV-1985"),
                DemoPurchaseSpec(26, 194000, PurchaseUnit.CARTON, "Rathi Agencies", "INV-1891")
            ),
            item(
                "Detergent", "Washing Powder 1kg", "20 pkt bag", PurchaseUnit.PACKET,
                "Surf, Washing Powder",
                DemoPurchaseSpec(5, 7600, PurchaseUnit.PACKET, "Rathi Agencies", "INV-2007"),
                DemoPurchaseSpec(20, 7500, PurchaseUnit.PACKET, "Metro Distributors", "INV-1918")
            ),
            item(
                "Biscuits", "Glucose Family Pack", "48 pkt carton", PurchaseUnit.CARTON,
                "Parle, Biscuit Carton",
                DemoPurchaseSpec(2, 86000, PurchaseUnit.CARTON, "Rathi Agencies", "INV-2043"),
                DemoPurchaseSpec(16, 85000, PurchaseUnit.CARTON, "Metro Distributors", "INV-1946")
            ),
            item(
                "Packaged Snacks", "Namkeen Sev 200g", "30 pkt carton", PurchaseUnit.CARTON,
                "Farsan, Bhujia, Snacks",
                DemoPurchaseSpec(4, 114000, PurchaseUnit.CARTON, "Sahyadri Foods", "INV-2019"),
                DemoPurchaseSpec(19, 112000, PurchaseUnit.CARTON, "Sahyadri Foods", "INV-1922")
            )
        )
    }

    fun toPurchaseRecord(productId: Long, spec: DemoPurchaseSpec, today: LocalDate = LocalDate.now()): PurchaseRecord =
        PurchaseRecord(
            productId = productId,
            purchaseDateEpochDay = today.minusDays(spec.daysAgo).toEpochDay(),
            costPaise = spec.costPaise,
            unit = spec.unit,
            supplierName = spec.supplierName,
            invoiceRef = spec.invoiceRef,
            notes = "Illustrative demo price",
            isDemo = true
        )
}
